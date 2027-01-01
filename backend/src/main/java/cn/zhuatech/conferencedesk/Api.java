package cn.zhuatech.conferencedesk;

import static cn.zhuatech.conferencedesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-ConferenceDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.customer() != "customer".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r,
      @RequestHeader(value = "X-ConferenceDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u);
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-ConferenceDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          op.matches("会议|报名|签到|冻结|改密|退款|账号|已读|票档|结算") ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "账号、名称或记录重复，请刷新核对"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  @GetMapping("/page")
  @Transactional(isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "0") int mid,
      @RequestParam(defaultValue = "false") boolean export) {
    User u = current(r);
    if (page < 1 || page > 100000 || q.length() > 80 || mid < 0) throw new Problem("筛选条件无效");
    var args = new ArrayList<Object>();
    String source, search, sort = "id desc";
    String occupancy = "coalesce(sum(if(state in ('待确认','已报名','退款中','已签到'),qty,0)),0)";
    switch (kind) {
      case "会议" -> {
        u.require(u.admin() || u.customer());
        source =
            "select id,name,venue,starts,ends,opens,closes,capacity,per_order,queue_on,refund_on,notice,fields,display_mode,first_no,digits,enabled,revision,cover is not null as image,(select "
                + occupancy
                + " from booking where mid=m.id) as taken,case when enabled=0 then '暂停' when ?>=closes then '已截止' when ?<opens then '未开放' when capacity<=(select "
                + occupancy
                + " from booking where mid=m.id) then '已满' else '报名中' end state from meeting m"
                + (u.admin() ? "" : " where enabled=1");
        args.add(now());
        args.add(now());
        search = "concat(name,' ',venue)";
      }
      case "票档" -> {
        u.require(u.admin());
        source =
            "select t.*,m.name meeting,if(t.enabled=1,'开放','暂停') state,(select "
                + occupancy
                + " from booking where tid=t.id) taken from tier t join meeting m on m.id=t.mid";
        search = "concat(name,meeting)";
      }
      case "嘉宾" -> {
        u.require(u.admin());
        source = "select * from guest";
        search = "concat(name,job)";
      }
      case "议程" -> {
        u.require(u.admin());
        source =
            "select a.*,m.name meeting,g.name speaker from agenda a join meeting m on m.id=a.mid join guest g on g.id=a.gid";
        search = "concat(name,meeting,speaker,hall)";
        sort = "begins,hall,id";
      }
      case "渠道" -> {
        u.require(u.admin() || u.kind().equals("partner"));
        source =
            "select c.*,a.label agent,m.name meeting,if(c.enabled=1,'开放','暂停') state,coalesce(sum(if(b.state in ('已报名','已签到','退款中'),b.qty,0)),0) people,coalesce(sum(if(b.state in ('已报名','已签到','退款中'),b.amount,0)),0) revenue,coalesce(sum(if(b.state='已签到' and b.settled is null,b.commission,0)),0) payable,coalesce(sum(if(b.settled is not null,b.commission,0)),0) received from channel c join account a on a.id=c.partner join meeting m on m.id=c.mid left join booking b on b.cid=c.id "
                + (u.admin() ? "" : "where c.partner=? ")
                + "group by c.id,a.label,m.name";
        if (!u.admin()) args.add(u.id());
        search = "concat(name,agent,meeting)";
      }
      case "报名", "候补", "我的报名" -> {
        u.require(kind.equals("我的报名") ? u.customer() : u.admin() || u.kind().equals("gate"));
        source =
            "select b.id,b.mid,b.tid,b.serial_no,b.qty,b.group_name,b.state,b.created,b.checked,b.due,m.name meeting,m.venue,m.starts,m.refund_on,t.name tier,if(b.state='候补',(select count(*) from booking w where w.mid=b.mid and w.tid=b.tid and w.state='候补' and w.id<=b.id),null) position_no,"
                + (u.kind().equals("gate")
                    ? "a.label"
                    : "b.contacts,b.answers,b.paid,b.amount,a.label, "
                        + (u.customer()
                            ? "if(b.state='已报名',b.code,null) code"
                            : "b.cid,c.name channel,b.commission,b.settled"))
                + " from booking b join meeting m on b.mid=m.id join tier t on t.id=b.tid join account a on a.id=b.owner_id left join channel c on b.cid=c.id where 1=1";
        if (u.customer()) {
          source += " and b.owner_id=?";
          args.add(u.id());
        }
        if (u.kind().equals("gate")) {
          source += " and b.mid=(select gate_mid from account where id=?)";
          args.add(u.id());
        }
        if (kind.equals("候补")) source += " and b.state in ('候补','待确认')";
        search =
            "concat(meeting,label,serial_no,tier,coalesce(group_name,'')"
                + (u.admin() ? ",contacts,coalesce(channel,'')" : "")
                + ")";
      }
      case "账号" -> {
        u.require(u.admin());
        source =
            "select id,label,login,kind,balance,gate_mid,enabled,if(enabled=1,'启用','已冻结') state from account";
        search = "concat(label,login)";
      }
      case "通知" -> {
        source =
            "select n.*,m.name meeting,if(seen=1,'已读','未读') state from notice n join meeting m on m.id=n.mid where recipient=?";
        args.add(u.id());
        search = "concat(body,meeting)";
      }
      case "流水", "退款台账" -> {
        u.require(u.admin() || u.customer() && kind.equals("流水"));
        source =
            "select l.*,a.label,a.login,b.serial_no,b.mid,m.name meeting from ledger l join account a on a.id=l.uid left join booking b on l.bid=b.id left join meeting m on m.id=b.mid where 1=1"
                + (u.admin() ? "" : " and l.uid=?")
                + (kind.equals("退款台账") ? " and l.action='退款'" : "");
        if (!u.admin()) args.add(u.id());
        search = "concat(label,login,action,coalesce(meeting,''),coalesce(serial_no,''))";
      }
      case "统计" -> {
        u.require(u.admin());
        source =
            "select max(b.id) id,b.mid,m.name meeting,t.name tier,date(b.created) day_of,count(*) orders,sum(b.qty) people,sum(if(b.state='已签到',b.qty,0)) arrived,sum(if(b.paid is null,0,b.amount)) gross,sum(if(b.state='已退款',b.amount,0)) refunded,sum(if(b.state in ('已报名','已签到','退款中'),b.amount,0)) revenue from booking b join meeting m on m.id=b.mid join tier t on t.id=b.tid group by b.mid,m.name,t.id,t.name,date(b.created)";
        sort = "day_of desc,id desc";
        search = "concat(meeting,tier,day_of)";
      }
      case "审计" -> {
        u.require(u.admin());
        source = "select * from audit";
        search = "concat(actor,action,target,result)";
      }
      default -> throw new Problem("未知列表");
    }
    String from = " from (" + source + ") z where locate(?, " + search + ")>0";
    args.add(q.strip());
    if (mid > 0 && !kind.matches("审计|账号|嘉宾")) {
      from += kind.equals("会议") ? " and id=?" : " and mid=?";
      args.add(mid);
    }
    if (!state.isBlank()) {
      if (!kind.matches("会议|票档|渠道|报名|候补|我的报名|账号|通知")) throw new Problem("当前列表没有状态筛选");
      from += " and state=?";
      args.add(state);
    }
    int total = db.queryForObject("select count(*)" + from, Integer.class, args.toArray());
    if (export) {
      u.require(u.admin());
      if (total > 10000) throw new Problem("请缩小到一万条以内");
      book.audit(u.login(), "导出", kind + " " + total, "成功");
    }
    return Map.of(
        "total",
        total,
        "rows",
        db.queryForList(
            "select *"
                + from
                + " order by "
                + sort
                + (export ? "" : " limit 8 offset " + ((page - 1) * 8)),
            args.toArray()));
  }

  @GetMapping("/options")
  Object options(HttpServletRequest r) {
    User u = current(r);
    var meetings =
        db.queryForList(
            "select id,name from meeting "
                + (u.kind().equals("gate")
                    ? " where id=(select gate_mid from account where id=" + u.id() + ")"
                    : u.admin() ? "" : "where enabled=1")
                + " order by id desc");
    return Map.of(
        "mid",
        meetings,
        "gid",
        u.admin() ? db.queryForList("select id,name from guest order by name") : List.of(),
        "partner",
        u.admin()
            ? db.queryForList(
                "select id,concat(label,' / ',login) name from account where kind='partner' and enabled=1")
            : List.of(),
        "balance",
        book.one("select balance from account where id=?", u.id()).get("balance"),
        "unread",
        db.queryForObject(
            "select count(*) from notice where recipient=? and seen=0", Integer.class, u.id()));
  }

  @GetMapping("/program/{mid}")
  Object program(
      HttpServletRequest r, @PathVariable int mid, @RequestParam(defaultValue = "") String token) {
    var u = current(r);
    var m = book.one("select enabled,display_mode from meeting where id=?", mid);
    u.require(u.admin() || u.customer() && Book.num(m, "enabled") == 1);
    return Map.of(
        "channel",
        token.isEmpty()
            ? ""
            : book.one(
                    "select name from channel where mid=? and binary token=? and enabled=1",
                    mid,
                    token)
                .get("name"),
        "tiers",
        db.queryForList(
            "select t.id,t.name,t.price,t.enabled,t.capacity-(select coalesce(sum(qty),0) from booking where tid=t.id and state in ('待确认','已报名','已签到','退款中')) remaining from tier t where t.mid=? order by t.id",
            mid),
        "agenda",
        u.admin() || "1".equals(m.get("display_mode"))
            ? db.queryForList(
                "select a.name,a.hall,a.begins,a.finishes,g.name speaker,g.job,g.bio from agenda a join guest g on a.gid=g.id where mid=? order by begins,hall",
                mid)
            : List.of());
  }

  @GetMapping("/cover/{mid}")
  ResponseEntity<byte[]> image(HttpServletRequest r, @PathVariable int mid) {
    var u = current(r);
    byte[] data =
        (byte[])
            book.one(
                    "select cover from meeting where id=? and cover is not null"
                        + (u.admin() ? "" : " and enabled=1"),
                    mid)
                .get("cover");
    return ResponseEntity.ok().header("Content-Type", "image/jpeg").body(data);
  }
}
