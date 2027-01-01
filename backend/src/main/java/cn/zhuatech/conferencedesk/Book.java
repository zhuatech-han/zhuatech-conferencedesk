package cn.zhuatech.conferencedesk;

import static cn.zhuatech.conferencedesk.Rules.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  User active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where enabled=1 and id=? and revision=?"
                    + (lock ? " for share" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "请重新登录");
    return u;
  }

  void audit(String actor, String action, String target, String result) {
    db.update(
        "insert into audit(actor,action,target,result,created) values(?,?,?,?,?)",
        actor,
        action,
        target,
        result,
        now());
  }

  int last() {
    return db.queryForObject("select last_insert_id()", Integer.class);
  }

  static int range(Map<String, String> d, String k, int min, int max) {
    String s = field(d, k, 9);
    if (!s.matches("[0-9]+") || Integer.parseInt(s) < min || Integer.parseInt(s) > max)
      throw new Problem(k + " 请输入 " + min + " 到 " + max + " 的整数");
    return Integer.parseInt(s);
  }

  static LocalDateTime date(Map<String, String> d, String key) {
    try {
      return LocalDateTime.parse(field(d, key, 19).replace(" ", "T"));
    } catch (java.time.format.DateTimeParseException ex) {
      throw new Problem("请核对日期和时间");
    }
  }

  static String optional(Map<String, String> d, String key, int max) {
    return d.getOrDefault(key, "").isBlank() ? "" : field(d, key, max);
  }

  static int num(Map<String, Object> row, String k) {
    return ((Number) row.get(k)).intValue();
  }

  Map<String, Object> one(String sql, Object... params) {
    var rows = db.queryForList(sql, params);
    if (rows.isEmpty()) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  static void check(boolean ok, String message) {
    if (!ok) throw new Problem(409, message);
  }

  static String[] fields(String s) {
    String[] a = s.isEmpty() ? new String[0] : s.split("；", -1);
    if (a.length > 5
        || Arrays.stream(a)
            .anyMatch(x -> x.isBlank() || x.startsWith("|") || x.endsWith("|") || x.contains("||")))
      throw new Problem("最多五个字段，请检查分隔符");
    return a;
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    active(u, false);
    String op = field(d, "op", 16);
    int i = d.containsKey("id") ? id(d, "id") : 0;
    switch (op) {
      case "会议" -> {
        u.require(u.admin());
        var starts = date(Map.of("t", field(d, "starts", 10) + "T00:00"), "t").toLocalDate();
        var ends = date(Map.of("t", field(d, "ends", 10) + "T00:00"), "t").toLocalDate();
        var opens = date(d, "opens");
        var closes = date(d, "closes");
        check(
            !ends.isBefore(starts) && opens.isBefore(closes) && !closes.toLocalDate().isAfter(ends),
            "报名时段或会议日期无效");
        int cap = range(d, "capacity", 1, 99999), per = range(d, "per_order", 1, Math.min(20, cap));
        String custom = optional(d, "fields", 240);
        fields(custom);
        var values =
            new ArrayList<Object>(
                List.of(
                    field(d, "name", 60),
                    field(d, "venue", 80),
                    starts,
                    ends,
                    opens,
                    closes,
                    cap,
                    per,
                    range(d, "enabled", 0, 1),
                    range(d, "queue_on", 0, 1),
                    range(d, "refund_on", 0, 1),
                    optional(d, "notice", 1000),
                    custom,
                    range(d, "display_mode", 0, 1),
                    range(d, "first_no", 1, 999999),
                    range(d, "digits", 3, 9)));
        String set =
            "name=?,venue=?,starts=?,ends=?,opens=?,closes=?,capacity=?,per_order=?,enabled=?,queue_on=?,refund_on=?,notice=?,fields=?,display_mode=?,first_no=?,digits=?";
        if (d.containsKey("cover")) {
          set += ",cover=?";
          values.add(Pictures.clean(d.get("cover")));
        }
        if (i == 0) {
          db.update("insert into meeting set " + set, values.toArray());
          i = last();
        } else {
          var m = one("select * from meeting where id=? for update", i);
          check(
              num(m, "first_no") == id(d, "first_no")
                  || db.queryForList("select id from booking where mid=? limit 1", i).isEmpty(),
              "已有报名不可更改起始号码");
          check(
              db.queryForObject(
                      "select count(*) from agenda where mid=? and (date(begins)<? or date(finishes)>?)",
                      Integer.class,
                      i,
                      starts,
                      ends)
                  == 0,
              "请先调整议程日期");
          check(
              db.queryForObject(
                      "select coalesce(sum(qty),0) from booking where mid=? and state in ('已报名','已签到','退款中','待确认')",
                      Integer.class,
                      i)
                  <= cap,
              "容量不能小于已占人数");
          values.add(i);
          values.add(id(d, "revision"));
          check(
              db.update(
                      "update meeting set "
                          + set
                          + ",revision=revision+1 where id=? and revision=?",
                      values.toArray())
                  == 1,
              "会议已变更，请重新打开");
        }
      }
      case "账号" -> {
        u.require(u.admin());
        String login = field(d, "login", 32), kind = field(d, "kind", 12);
        check(
            login.matches("[a-zA-Z0-9_-]{3,32}") && kind.matches("gate|partner|customer"),
            "请核对账号格式与角色");
        db.update(
            "insert into account(login,label,passhash,kind,created,gate_mid) values(?,?,?,?,?,?)",
            login,
            field(d, "label", 40),
            encoder.encode(password(d.get("password"))),
            kind,
            now(),
            kind.equals("gate") ? id(d, "mid") : null);
        i = last();
      }
      case "冻结", "启用" -> {
        u.require(u.admin());
        int on = op.equals("启用") ? 1 : 0;
        check(
            db.update(
                    "update account set enabled=?,revision=revision+1 where id=? and enabled<>? and kind<>'admin'",
                    on,
                    i,
                    on)
                == 1,
            "状态已改变");
      }
      case "改密" -> {
        check(
            encoder.matches(
                password(d.get("old")),
                one("select passhash from account where id=?", u.id()).get("passhash").toString()),
            "原密码错误");
        db.update(
            "update account set revision=revision+1,passhash=? where id=?",
            encoder.encode(password(d.get("password"))),
            u.id());
      }
      case "已读" -> {
        check(
            db.update("update notice set seen=1 where id=? and recipient=?", i, u.id()) == 1,
            "未找到通知");
      }
      case "充值" -> {
        u.require(u.admin());
        long amount = cents(d, "amount");
        check(amount > 0, "金额应大于零");
        check(
            db.update(
                    "update account set balance=balance+? where id=? and kind='customer' and enabled=1",
                    amount,
                    i)
                == 1,
            "非有效会员");
        db.update(
            "insert into ledger(uid,action,amount,reference_no,created) values(?,'充值',?,?,?)",
            i,
            amount,
            field(d, "reference_no", 48),
            now());
      }
      case "嘉宾" -> {
        u.require(u.admin());
        var v = List.of(field(d, "name", 40), field(d, "job", 80), field(d, "bio", 800));
        if (i == 0) {
          db.update("insert into guest(name,job,bio) values(?,?,?)", v.toArray());
          i = last();
        } else
          check(
              db.update(
                      "update guest set name=?,job=?,bio=? where id=?",
                      v.get(0),
                      v.get(1),
                      v.get(2),
                      i)
                  == 1,
              "嘉宾不存在");
      }
      case "票档", "议程", "渠道", "随机分组", "群发", "报名", "扫码" -> {
        int mid = id(d, "mid");
        if (op.equals("报名")) u.require(u.customer());
        else if (op.equals("扫码")) gate(u, mid);
        else u.require(u.admin());
        var m = lock(mid);
        switch (op) {
          case "票档" -> {
            int cap = range(d, "capacity", 1, 99999);
            var price = cents(d, "price");
            int on = range(d, "enabled", 0, 1);
            String name = field(d, "name", 40);
            if (i == 0) {
              db.update(
                  "insert into tier(mid,name,price,capacity,enabled) values(?,?,?,?,?)",
                  mid,
                  name,
                  price,
                  cap,
                  on);
              i = last();
            } else {
              check(occupied(mid, i) <= cap, "票档人数已超过新限额");
              check(
                  db.update(
                          "update tier set name=?,price=?,capacity=?,enabled=? where id=? and mid=?",
                          name,
                          price,
                          cap,
                          on,
                          i,
                          mid)
                      == 1,
                  "票档不属于本场");
            }
            promote(m);
          }
          case "议程" -> {
            var a = date(d, "begins");
            var b = date(d, "finishes");
            String hall = field(d, "hall", 60);
            int gid = id(d, "gid");
            String name = field(d, "name", 80);
            check(
                a.isBefore(b)
                    && a.toLocalDate().equals(b.toLocalDate())
                    && !a.toLocalDate().isBefore(LocalDate.parse(m.get("starts").toString()))
                    && !b.toLocalDate().isAfter(LocalDate.parse(m.get("ends").toString())),
                "请在会议日期内选择同一天的有效时段");
            one("select id from guest where id=? for update", gid);
            check(
                db.queryForList(
                        "select id from agenda where (gid=? or (mid=? and hall=?)) and id<>? and begins<? and finishes>?",
                        gid,
                        mid,
                        hall,
                        i,
                        b,
                        a)
                    .isEmpty(),
                "嘉宾或分会场时段冲突");
            if (i == 0) {
              db.update(
                  "insert into agenda(mid,gid,name,hall,begins,finishes) values(?,?,?,?,?,?)",
                  mid,
                  gid,
                  name,
                  hall,
                  a,
                  b);
              i = last();
            } else
              check(
                  db.update(
                          "update agenda set gid=?,name=?,hall=?,begins=?,finishes=? where id=? and mid=?",
                          gid,
                          name,
                          hall,
                          a,
                          b,
                          i,
                          mid)
                      == 1,
                  "议程不属于本场");
          }
          case "渠道" -> {
            int partner = id(d, "partner");
            one("select id from account where id=? and kind='partner' and enabled=1", partner);
            int rate = range(d, "rate", 0, 100), on = range(d, "enabled", 0, 1);
            String name = field(d, "name", 40);
            if (i == 0) {
              db.update(
                  "insert into channel(mid,name,partner,token,rate,enabled) values(?,?,?,?,?,?)",
                  mid,
                  name,
                  partner,
                  uuid(),
                  rate,
                  on);
              i = last();
            } else
              check(
                  db.update(
                          "update channel set name=?,rate=?,enabled=? where id=? and mid=? and partner=?",
                          name,
                          rate,
                          on,
                          i,
                          mid,
                          partner)
                      == 1,
                  "渠道归属不可修改");
          }
          case "随机分组" -> {
            int n = range(d, "groups", 2, 100);
            var ids =
                db.queryForList(
                    "select id from booking where mid=? and state in ('已报名','已签到')",
                    Integer.class,
                    mid);
            check(!ids.isEmpty(), "暂无可分组报名");
            Collections.shuffle(ids);
            int index = 0;
            for (int bid : ids)
              db.update(
                  "update booking set group_name=? where id=?", "第" + (index++ % n + 1) + "组", bid);
            i = mid;
          }
          case "群发" -> {
            String g = optional(d, "group_name", 32);
            check(
                db.update(
                        "insert into notice(recipient,mid,body,created) select distinct owner_id,mid,?,? from booking where mid=? and state in ('已报名','已签到') and (?='' or group_name=?)",
                        field(d, "body", 400),
                        now(),
                        mid,
                        g,
                        g)
                    > 0,
                "未找到接收人");
            i = mid;
          }
          case "扫码" -> {
            i =
                num(
                    one(
                        "select id from booking where mid=? and binary code=?",
                        mid,
                        field(d, "code", 36)),
                    "id");
            signin(m, i);
          }
          case "报名" -> {
            promote(m);
            i = register(u, d, m);
          }
        }
      }
      case "签到", "分组", "取消", "申请退款", "同意退款", "拒绝退款", "确认转正", "手动转正", "结算" -> {
        var ref = one("select mid,owner_id from booking where id=?", i);
        int mid = num(ref, "mid");
        if (op.equals("签到")) gate(u, mid);
        else if (op.matches("取消|申请退款|确认转正"))
          u.require(u.admin() || (u.customer() && num(ref, "owner_id") == u.id()));
        else u.require(u.admin());
        check(id(d, "mid") == mid, "请核对会议");
        var m = lock(mid);
        var b = one("select * from booking where id=? for update", i);
        String state = b.get("state").toString();
        int uid = num(b, "owner_id");
        long amount = lng(b, "amount");
        switch (op) {
          case "签到" -> signin(m, i);
          case "分组" -> {
            check(state.matches("已报名|已签到"), "仅正式报名可分组");
            db.update("update booking set group_name=? where id=?", field(d, "group_name", 32), i);
          }
          case "申请退款" -> {
            check(
                state.equals("已报名") && amount > 0 && num(m, "refund_on") == 1,
                "仅可申请已支付未签到且开放退款的订单");
            state(i, "退款中");
            managers(mid, i, "退款待处理");
          }
          case "拒绝退款" -> {
            check(state.equals("退款中"), "退款状态已变更");
            state(i, "已报名");
          }
          case "同意退款", "取消" -> {
            if (op.equals("同意退款")) check(state.equals("退款中"), "没有待处理退款");
            else
              check(
                  state.matches("候补|待确认") || state.equals("已报名") && (amount == 0 || u.admin()),
                  "当前不可取消，请核对退款条件");
            boolean refund = b.get("paid") != null && amount > 0;
            if (refund) wallet(uid, i, amount, "退款");
            state(i, refund ? "已退款" : "已取消");
            promote(m);
          }
          case "手动转正", "确认转正" -> {
            check(state.equals("待确认") && now().isBefore(time(b, "due")), "请在获得名额后限时确认");
            check(op.equals("确认转正") ? u.customer() : amount == 0, "付费候补请由本人确认扣款");
            pay(b);
          }
          case "结算" -> {
            check(
                state.equals("已签到")
                    && b.get("cid") != null
                    && b.get("settled") == null
                    && lng(b, "commission") > 0,
                "没有可结算佣金");
            db.update("update booking set settled=? where id=?", now(), i);
            db.update(
                "insert into ledger(uid,bid,action,amount,created) select partner,?,'渠道结算',?,? from channel where id=?",
                i,
                b.get("commission"),
                now(),
                b.get("cid"));
          }
        }
        if (!op.matches("签到|手动转正|确认转正|结算"))
          notify(uid, mid, i, "订单 " + b.get("serial_no") + " · " + op);
      }
      default -> throw new Problem("未知操作");
    }
    audit(u.login(), op, "ID " + i, "成功");
    return Map.of("id", i);
  }

  static long lng(Map<String, Object> r, String k) {
    return ((Number) r.get(k)).longValue();
  }

  static String uuid() {
    return UUID.randomUUID().toString();
  }

  static long cents(Map<String, String> d, String k) {
    String v = field(d, k, 9);
    if (!v.matches("[0-9]{1,6}(\\.[0-9]{1,2})?")) throw new Problem("请输入有效金额，最多两位小数");
    return new java.math.BigDecimal(v).movePointRight(2).longValueExact();
  }

  static LocalDateTime time(Map<String, Object> m, String key) {
    return LocalDateTime.parse(m.get(key).toString().replace(' ', 'T'));
  }

  void gate(User u, int mid) {
    u.require(
        u.admin()
            || u.kind().equals("gate")
                && !db.queryForList("select id from account where id=? and gate_mid=?", u.id(), mid)
                    .isEmpty());
  }

  Map<String, Object> lock(int mid) {
    return one("select * from meeting where id=? for update", mid);
  }

  int occupied(int mid, int tid) {
    return db.queryForObject(
        "select coalesce(sum(qty),0) from booking where mid=? and (?=0 or tid=?) and state in ('已签到','已报名','待确认','退款中')",
        Integer.class,
        mid,
        tid,
        tid);
  }

  boolean room(Map<String, Object> m, Map<String, Object> t, int qty) {
    int mid = num(m, "id");
    return occupied(mid, 0) + qty <= num(m, "capacity")
        && occupied(mid, num(t, "id")) + qty <= num(t, "capacity");
  }

  void notify(int uid, int mid, int bid, String msg) {
    db.update(
        "insert into notice(recipient,mid,bid,body,created) values(?,?,?,?,?)",
        uid,
        mid,
        bid,
        msg,
        now());
  }

  void managers(int mid, int bid, String msg) {
    db.update(
        "insert into notice(recipient,mid,bid,body,created) select id,?,?,?,? from account where kind='admin' and enabled=1",
        mid,
        bid,
        msg,
        now());
  }

  void state(int bid, String state) {
    db.update("update booking set state=?,due=null where id=?", state, bid);
  }

  void wallet(int uid, int bid, long delta, String event) {
    check(
        db.update(
                "update account set balance=balance+? where id=? and balance+?>=0",
                delta,
                uid,
                delta)
            == 1,
        "储值余额不足");
    db.update(
        "insert into ledger(uid,bid,action,amount,created) values(?,?,?,?,?)",
        uid,
        bid,
        event,
        delta,
        now());
  }

  void pay(Map<String, Object> b) {
    int uid = num(b, "owner_id"), bid = num(b, "id"), mid = num(b, "mid");
    long amount = lng(b, "amount");
    if (amount > 0) wallet(uid, bid, -amount, "报名扣款");
    db.update("update booking set state='已报名',due=null,paid=? where id=?", now(), bid);
    notify(uid, mid, bid, "报名成功 · " + b.get("serial_no"));
    managers(mid, bid, "新报名 · " + b.get("serial_no"));
  }

  void signin(Map<String, Object> m, int bid) {
    int mid = num(m, "id");
    check(
        !now().toLocalDate().isBefore(LocalDate.parse(m.get("starts").toString()))
            && !now().toLocalDate().isAfter(LocalDate.parse(m.get("ends").toString())),
        "不在会议日期内");
    check(
        db.update(
                "update booking set state='已签到',checked=? where id=? and mid=? and state='已报名'",
                now(),
                bid,
                mid)
            == 1,
        "已签到或无有效票");
    var b = one("select * from booking where id=?", bid);
    notify(num(b, "owner_id"), mid, bid, "签到成功 · " + b.get("serial_no"));
  }

  static String answers(Map<String, String> d, String raw) {
    StringJoiner out = new StringJoiner("；");
    int n = 0;
    for (String item : fields(raw)) {
      String[] parts = item.split("[|]");
      String answer = field(d, "f" + n++, 80);
      if (parts.length > 1 && !Arrays.asList(parts).subList(1, parts.length).contains(answer))
        throw new Problem("请选择有效选项");
      out.add(parts[0] + "：" + answer);
    }
    return out.toString();
  }

  static String contacts(Map<String, String> d, int count) {
    StringJoiner out = new StringJoiner("；");
    var seen = new HashSet<String>();
    for (int j = 0; j < count; j++) {
      String phone = field(d, "phone" + j, 16);
      if (!phone.matches("[+]?[0-9]{7,15}") || !seen.add(phone))
        throw new Problem("请逐人填写有效且不同的联系电话");
      out.add(field(d, "person" + j, 32) + " " + phone);
    }
    return out.toString();
  }

  int register(User u, Map<String, String> d, Map<String, Object> m) {
    int mid = num(m, "id"), tid = id(d, "tid"), qty = range(d, "qty", 1, num(m, "per_order"));
    check(
        num(m, "enabled") == 1
            && !now().isBefore(time(m, "opens"))
            && now().isBefore(time(m, "closes")),
        "不在报名开放时段");
    var t = one("select * from tier where mid=? and id=? and enabled=1", mid, tid);
    check(
        cents(d, "price") == lng(t, "price") && id(d, "revision") == num(m, "revision"),
        "价格或报名规则已变，请重新打开");
    String token = optional(d, "token", 36);
    Integer cid = null;
    int rate = 0;
    if (!token.isBlank()) {
      var c =
          one(
              "select c.* from channel c join account a on a.id=c.partner where c.mid=? and binary c.token=? and c.enabled=1 and a.enabled=1",
              mid,
              token);
      cid = num(c, "id");
      rate = num(c, "rate");
    }
    boolean ok = room(m, t, qty);
    check(!ok || !"wait".equals(d.get("intent")), "已有空位，请刷新后确认购买");
    check(ok || num(m, "queue_on") == 1, "名额不足");
    long price = qty * lng(t, "price");
    String serial =
        String.format(
            Locale.ROOT,
            "%0" + num(m, "digits") + "d",
            num(m, "first_no")
                + db.queryForObject(
                    "select count(*) from booking where mid=?", Integer.class, mid));
    String req = field(d, "request_id", 36);
    if (!req.matches("[0-9a-f-]{36}")) throw new Problem("提交编号无效");
    db.update(
        "insert into booking(mid,tid,cid,owner_id,serial_no,qty,contacts,answers,amount,commission,state,created,code,request_id) values(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        mid,
        tid,
        cid,
        u.id(),
        serial,
        qty,
        contacts(d, qty),
        answers(d, m.get("fields").toString()),
        price,
        price * rate / 100,
        "候补",
        now(),
        uuid(),
        req);
    int bid = last();
    if (ok) pay(one("select * from booking where id=?", bid));
    else notify(u.id(), mid, bid, "进入候补 · " + serial);
    return bid;
  }

  void promote(Map<String, Object> m) {
    int mid = num(m, "id");
    for (var b :
        db.queryForList(
            "select * from booking where mid=? and state='待确认' and due<=?", mid, now())) {
      state(num(b, "id"), "已过期");
      notify(num(b, "owner_id"), mid, num(b, "id"), "候补确认已超时");
    }
    for (var b :
        db.queryForList("select * from booking where mid=? and state='候补' order by id", mid)) {
      int bid = num(b, "id");
      if (!now().isBefore(time(m, "closes"))) {
        state(bid, "已过期");
        continue;
      }
      if (num(m, "enabled") == 0) break;
      var t = one("select * from tier where id=?", b.get("tid"));
      if (num(t, "enabled") == 1 && room(m, t, num(b, "qty"))) {
        var until = now().plusHours(2);
        if (until.isAfter(time(m, "closes"))) until = time(m, "closes");
        db.update("update booking set state='待确认',due=? where id=?", until, bid);
        notify(num(b, "owner_id"), mid, bid, "名额已保留，请在 " + until + " 前到我的报名确认");
      }
    }
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 30000)
  @Transactional
  public void scan() {
    for (int mid :
        db.queryForList(
            "select distinct mid from booking where state in ('候补','待确认') order by mid",
            Integer.class)) promote(lock(mid));
  }
}
