export const labels = {
  name: "名称",
  venue: "地点",
  starts: "开始日期",
  ends: "结束日期",
  opens: "开放报名",
  closes: "截止报名",
  capacity: "人数上限",
  per_order: "每单上限",
  enabled: "开放状态",
  queue_on: "满员候补",
  refund_on: "在线退款",
  notice: "报名须知",
  fields: "自定义字段",
  display_mode: "展示栏目",
  first_no: "起始号码",
  digits: "号码位数",
  taken: "已占名额",
  state: "状态",
  quota: "已占 / 上限",
  id: "编号",
  cover: "须知封面",
};
export const forms = {
  会议: "name venue starts ends opens closes capacity per_order enabled queue_on refund_on notice fields display_mode first_no digits cover",
};
export const choices = {
  enabled: ["暂停", "开放"],
  queue_on: ["关闭", "开启"],
  refund_on: ["关闭", "开启"],
  display_mode: ["仅基本信息", "含嘉宾议程"],
};
export const columns = { 会议: "name state venue starts closes quota" };
export const titles = { 会议: "会议管理" };
export const states = { 会议: ["报名中", "已截止", "已满", "未开放", "暂停"] };
export const defaults = {
  enabled: 1,
  queue_on: 1,
  refund_on: 1,
  display_mode: 1,
  digits: 5,
  first_no: 1,
  per_order: 5,
};
export const money = [],
  numeric = ["capacity", "taken"];
export function name(k) {
  return labels[k];
}
export function show(r, k) {
  let v = r[k];
  if (k === "quota") return r.taken + " / " + r.capacity;
  if (v === null || v === undefined || v === "") return "—";
  if (money.includes(k)) return "¥" + (Number(v) / 100).toFixed(2);
  if (k === "day_of") return String(v).slice(0, 10);
  if (k === "kind") return roles[v];
  return (
    choices[k]?.[v] ??
    String(v).replace(/^(\d{4}-\d\d-\d\d)T(\d\d:\d\d).*$/, "$1 $2")
  );
}
export function type(k) {
  if (["starts", "ends"].includes(k)) return "date";
  if (["opens", "closes", "begins", "finishes"].includes(k))
    return "datetime-local";
  if (
    [
      "qty",
      "rate",
      "groups",
      "capacity",
      "per_order",
      "first_no",
      "digits",
    ].includes(k)
  )
    return "number";
  return "text";
}
Object.assign(labels, {
  label: "姓名",
  kind: "角色",
  login: "账号",
  password: "新密码",
  old: "原密码",
  balance: "储值余额",
  gate_mid: "签到会议编号",
  mid: "会议",
  price: "单价（元）",
  job: "头衔",
  bio: "介绍",
  gid: "嘉宾",
  speaker: "嘉宾",
  hall: "分会场",
  begins: "开始时间",
  finishes: "结束时间",
  partner: "代理账号",
  rate: "佣金比例（%）",
  agent: "代理",
  people: "人数",
  revenue: "净额",
  payable: "待结算",
  received: "已结算",
  meeting: "会议",
  serial_no: "报名号",
  qty: "报名人数",
  contacts: "联系人",
  answers: "报名信息",
  amount: "金额（元）",
  group_name: "分组",
  groups: "组数",
  created: "记录时间",
  paid: "支付时间",
  due: "确认截止",
  checked: "签到时间",
  position_no: "候补位次",
  channel: "渠道",
  tier: "票档",
  commission: "佣金",
  settled: "结算时间",
  body: "通知内容",
  action: "操作",
  actor: "经办账号",
  target: "对象",
  result: "结果",
  reference_no: "入账凭证号",
  code: "电子票码",
  day_of: "报名日",
  orders: "提交单数",
  arrived: "已签到",
  gross: "支付总额",
  refunded: "已退款",
  bid: "报名记录编号",
});
Object.assign(forms, {
  票档: "mid name price capacity enabled",
  账号: "login label kind mid password",
  改密: "old password",
  嘉宾: "name job bio",
  议程: "mid name gid hall begins finishes",
  渠道: "mid partner name rate enabled",
  充值: "amount reference_no",
  随机分组: "mid groups",
  分组: "group_name",
  群发: "mid group_name body",
  扫码: "mid code",
  报名: "qty",
});
Object.assign(columns, {
  票档: "name meeting state price quota",
  嘉宾: "name job bio",
  议程: "name meeting begins hall speaker",
  渠道: "name meeting agent people revenue payable received",
  报名: "label state meeting tier qty group_name amount",
  我的报名: "meeting state tier qty amount group_name",
  候补: "label state meeting tier position_no due",
  通知: "body state meeting created",
  账号: "label state login kind balance",
  流水: "action label meeting amount created",
  退款台账: "label meeting serial_no amount created",
  统计: "meeting day_of tier orders people arrived gross refunded revenue",
  审计: "action actor target result created",
});
Object.assign(titles, {
  报名: "报名名单",
  候补: "候补名单",
  票档: "费用票档",
  嘉宾: "嘉宾档案",
  议程: "分日议程",
  渠道: "渠道业绩",
  统计: "每日统计",
  审计: "操作日志",
  流水: "收支流水",
  通知: "站内通知",
  账号: "账号管理",
});
const status = [
  "已报名",
  "已签到",
  "退款中",
  "已退款",
  "已取消",
  "候补",
  "待确认",
  "已过期",
];
Object.assign(states, {
  报名: status,
  我的报名: status,
  候补: ["候补", "待确认"],
  通知: ["未读", "已读"],
  账号: ["启用", "已冻结"],
  票档: ["开放", "暂停"],
  渠道: ["开放", "暂停"],
});
Object.assign(defaults, { qty: 1, kind: "customer", groups: 2 });
money.push(
  "price",
  "balance",
  "amount",
  "commission",
  "gross",
  "refunded",
  "revenue",
  "payable",
  "received",
);
export const roles = {
  customer: "参会者",
  gate: "签到员",
  partner: "渠道代理",
  admin: "管理员",
};
export const menus = {
  admin: [
    "会议",
    "票档",
    "嘉宾",
    "议程",
    "报名",
    "候补",
    "渠道",
    "统计",
    "流水",
    "退款台账",
    "通知",
    "账号",
    "审计",
  ],
  customer: ["会议", "我的报名", "通知", "流水"],
  partner: ["渠道", "通知"],
  gate: ["报名", "通知"],
};
export function actions(k, r, admin) {
  let list = [];
  if (admin && ["会议", "票档", "嘉宾", "议程", "渠道"].includes(k))
    list.push("编辑");
  if (k === "账号" && r.kind !== "admin") {
    list.push(r.enabled ? "冻结" : "启用");
    if (r.enabled && r.kind === "customer") list.push("充值");
  }
  if (k === "通知" && !r.seen) list.push("已读");
  if (["我的报名", "报名", "候补"].includes(k)) {
    if (r.state === "已报名") {
      if (k !== "我的报名") list.push("签到");
      if (admin || (k === "我的报名" && !r.amount)) list.push("取消");
      if (k === "我的报名" && r.amount && r.refund_on) list.push("申请退款");
    }
    if (admin && r.state === "退款中") list.push("同意退款", "拒绝退款");
    if (admin && ["已报名", "已签到"].includes(r.state)) list.push("分组");
    if (admin && r.state === "已签到" && r.commission && !r.settled)
      list.push("结算");
    if (["待确认", "候补"].includes(r.state) && (admin || k === "我的报名"))
      list.push("取消");
    if (r.state === "待确认" && k === "我的报名") list.push("确认转正");
    if (r.state === "待确认" && admin && !r.amount) list.push("手动转正");
  }
  return list;
}
