import { client, checks, pause, password } from "./client.js";
import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { readFileSync } from "node:fs";
const a = client(),
  g = client(),
  h = client(),
  p = client(),
  x = client(),
  y = client(),
  z = client(),
  anon = client();
await anon.call("session", null, 401);
await a.login();
await a.call("command", { op: "账号" }, 403, false);
const rows = async (c, k, params = {}) => (await c.list(k, params)).rows;
const get = async (c, k, params) => (await rows(c, k, params))[0];
let m = await get(a, "会议"),
  mid = m.id;
const trim = (m) => ({
  ...m,
  starts: m.starts.slice(0, 10),
  ends: m.ends.slice(0, 10),
  opens: m.opens.slice(0, 16),
  closes: m.closes.slice(0, 16),
});
await a.cmd("会议", { ...trim(m), cover: "abcd" }, 400);
await a.cmd("会议", { ...trim(m), fields: "1；2；3；4；5；6" }, 400);
await a.cmd("会议", {
  ...trim(m),
  cover: readFileSync("public/brand/logo.jpg").toString("base64"),
});
await a.cmd("会议", trim(m), 409);
m = await get(a, "会议");
assert((await a.call("cover/" + mid)).bytes.length > 100);
let accounts = [];
for (const [c, login, label, kind, scope] of [
  [g, "gate01", "西岸入口", "gate", mid],
  [h, "gate02", "临港入口", "gate", 9],
  [p, "partner01", "建筑学会", "partner"],
  [x, "guest01", "陈晓", "customer"],
  [y, "guest02", "周宁", "customer"],
  [z, "guest03", "徐文", "customer"],
  [null, "partner02", "设计分会", "partner"],
]) {
  let r = await a.cmd("账号", { login, label, kind, password, mid: scope });
  accounts.push(r.id);
  if (c)
    await c.login(login, password, kind === "customer" ? "customer" : "staff");
}
await x.list("报名", {}, 403);
await p.list("账号", {}, 403);
await g.list("审计", {}, 403);
await x.cmd("会议", {}, 403);
await x.list("会议", { export: true }, 403);
await pause(1200);
const credit = { id: accounts[3], amount: "500", reference_no: "DEMO-001" };
async function race(label, n, action, wins = 1) {
  let results = await Promise.all(
    Array.from({ length: n }, (_, i) => action(i)),
  );
  assert.equal(results.filter((r) => r.http === 200).length, wins);
  console.log(label, wins + "/" + n);
  return results;
}
await race("充值去重", 3, () => a.cmd("充值", credit, [200, 409]));
assert.equal((await x.call("options")).balance, 50000);
for (let j = 4; j < 6; j++)
  await a.cmd("充值", {
    ...credit,
    id: accounts[j],
    reference_no: "DEMO-00" + j,
  });
const tier = (name, price, capacity, more = {}) =>
  a.cmd("票档", { name, mid, enabled: 1, price, capacity, ...more });
let t = await tier("专业代表", 128, 100),
  free = await tier("学生旁听", 0, 1),
  other = await tier("材料展参观", 0, 30, { mid: 9 }),
  paused = await tier("闭门午餐", 60, 20, { enabled: 0 });
let ch = await a.cmd("渠道", {
  name: "建筑学会 · 华东",
  mid,
  partner: accounts[2],
  rate: 15,
  enabled: 1,
});
await a.cmd("渠道", {
  name: "设计分会",
  mid,
  partner: accounts[6],
  rate: 10,
  enabled: 1,
});
const channel = await get(p, "渠道");
assert.equal(channel.id, ch.id);
assert.equal((await rows(p, "渠道")).length, 1);
for (const [idx, speaker] of ["顾岩", "季云", "彭澄"].entries()) {
  const guest = await a.cmd("嘉宾", {
    name: speaker,
    job: ["建筑师", "研究员", "策展人"][idx],
    bio: [
      "专注旧城小尺度更新与步行空间。",
      "研究街区气候与低碳材料。",
      "策划公共艺术与河岸展览。",
    ][idx],
  });
  const dt = (idx === 2 ? m.ends : m.starts).slice(0, 10);
  let item = {
    mid,
    gid: guest.id,
    name: ["滨水公共空间的日常使用", "公共建筑的低碳改造", "让展览走出美术馆"][
      idx
    ],
    hall: ["主会场", "材料厅", "主会场"][idx],
    begins: dt + "T09:30",
    finishes: dt + "T10:20",
  };
  await a.cmd("议程", item);
  await a.cmd("议程", item, 409);
}
assert.equal((await x.call("program/" + mid)).agenda.length, 3);
await pause(2200);
const data = (more = {}) => ({
  mid,
  tid: t.id,
  revision: m.revision,
  price: 128,
  qty: 1,
  person0: "陈晓",
  phone0: "10000000001",
  f0: "城市设计院",
  f1: "普通",
  request_id: randomUUID(),
  token: channel.token,
  ...more,
});
for (let [opts, status] of [
  [{ qty: 6 }, 400],
  [{ qty: 2 }, 400],
  [{ price: 1 }, 409],
  [{ tid: other.id }, 404],
  [{ tid: paused.id }, 404],
  [{ mid: 9, tid: other.id, revision: 1, price: 0 }, 404],
  [{ token: "invalid" }, 404],
  [{ f1: "无" }, 400],
])
  await x.cmd("报名", data(opts), status);
let order = data({ qty: 2, phone1: "10000000002", person1: "陈晨" });
let first = await x.cmd("报名", order);
await x.cmd("报名", order, 409);
const b1 = await get(x, "我的报名");
assert.equal(b1.amount, 25600);
assert.equal((await x.call("options")).balance, 24400);
await y.cmd("申请退款", { mid, id: first.id }, 403);
await h.cmd("扫码", { mid, code: b1.code }, 403);
await a.cmd("扫码", { mid: 9, code: b1.code }, 404);
await a.cmd("签到", { mid: 9, id: first.id }, 409);
await race("同票核销", 4, () =>
  g.cmd("扫码", { mid, code: b1.code }, [200, 409]),
);
await g.cmd("签到", { mid, id: first.id }, 409);
await x.cmd("申请退款", { mid, id: first.id }, 409);
assert.equal((await get(p, "渠道")).payable, 3840);
await race("佣金结算", 3, () =>
  a.cmd("结算", { mid, id: first.id }, [200, 409]),
);
assert.equal((await get(p, "渠道")).received, 3840);
assert.equal((await rows(h, "报名")).length, 0);
assert(!("contacts" in (await get(g, "报名"))));
await pause(1400);
const clients = [x, y, z];
await race(
  "三人抢末席（含候补）",
  3,
  (i) =>
    clients[i].cmd(
      "报名",
      data({
        tid: free.id,
        price: 0,
        person0: ["陈晓", "周宁", "徐文"][i],
        token: "",
      }),
    ),
  3,
);
let wait = await rows(a, "候补");
assert.equal(wait.length, 2);
let full = await get(a, "报名", { q: "学生旁听", state: "已报名" });
assert(full);
await a.cmd("取消", { mid, id: full.id });
let offered = await get(a, "候补", { state: "待确认" });
assert.equal(offered.id, wait[1].id);
await a.cmd("手动转正", { mid, id: offered.id });
console.log("正式席 1/3，释放后 FIFO 通过");
await pause(1300);
const third = await y.cmd("报名", data({ person0: "周宁" }));
await y.cmd("申请退款", { id: third.id, mid });
await a.cmd("签到", { mid, id: third.id }, 409);
await a.cmd("拒绝退款", { mid, id: third.id });
await y.cmd("申请退款", { id: third.id, mid });
await race("退款并发", 4, () =>
  a.cmd("同意退款", { mid, id: third.id }, [200, 409]),
);
assert.equal((await y.call("options")).balance, 50000);
await pause(1300);
await z.cmd("报名", data({ person0: "徐文" }));
let mine = await x.cmd("报名", data());
await a.cmd("随机分组", { mid, groups: 2 });
await a.cmd("分组", { mid, id: mine.id, group_name: "研讨一组" });
await a.cmd("群发", {
  mid,
  body: "请于开场前 20 分钟到西岸艺术中心一楼签到。",
  group_name: "研讨一组",
});
const msg = await get(x, "通知");
assert(msg.body.includes("20"));
await y.cmd("已读", { id: msg.id }, 409);
await x.cmd("已读", { id: msg.id });
await a.cmd("冻结", { id: accounts[1] });
await h.call("session", null, 401);
await a.cmd("启用", { id: accounts[1] });
await h.call("session", null, 401);
for (const k of [
  "会议",
  "账号",
  "票档",
  "报名",
  "候补",
  "嘉宾",
  "议程",
  "渠道",
  "通知",
  "流水",
  "退款台账",
  "统计",
  "审计",
])
  console.log(k, (await a.list(k)).total);
console.log("HTTP checks", checks);
await pause(1500);
const small = await get(a, "会议", { mid: 9 });
await a.cmd("会议", { ...trim(small), capacity: 1, per_order: 1, queue_on: 0 });
const lastSeat = () =>
  data({ mid: 9, tid: other.id, revision: 2, token: "", price: 0 });
await race("关闭候补后跨账号抢总量", 9, (i) =>
  clients[i % 3].cmd("报名", lastSeat(), [200, 409]),
);
assert.equal((await get(a, "会议", { mid: 9 })).taken, 1);
assert.equal((await get(a, "会议", { mid })).taken, 5);
await a.cmd("会议", {
  ...trim(small),
  revision: 2,
  capacity: 1,
  per_order: 1,
  queue_on: 1,
});
await a.cmd("报名", lastSeat(), 403);
await x.cmd("报名", { ...lastSeat(), revision: 3 });
await z.cmd("报名", { ...lastSeat(), revision: 3 });
const winner = await get(a, "报名", { mid: 9, state: "已报名" });
await a.cmd("取消", { mid: 9, id: winner.id });
assert.equal((await get(x, "我的报名", { mid: 9 })).state, "待确认");
await z.cmd(
  "确认转正",
  { mid: 9, id: (await get(x, "我的报名", { mid: 9 })).id },
  403,
);
console.log("final checks", checks);
