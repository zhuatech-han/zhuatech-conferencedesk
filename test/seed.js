import { client, checks } from "./client.js";
const a = client();
await a.login();
const today = new Date(Date.now() + 28800000);
const date = (n) => new Date(+today + n * 86400000).toISOString().slice(0, 10);
export const meeting = {
  venue: "滨江国际会议中心",
  starts: date(0),
  ends: date(2),
  opens: date(-7) + "T09:00",
  closes: date(1) + "T20:00",
  capacity: 120,
  per_order: 5,
  enabled: 1,
  queue_on: 1,
  refund_on: 1,
  notice: "请携电子票至一楼服务台签到",
  fields: "单位；餐食|普通|素食",
  display_mode: 1,
  first_no: 1001,
  digits: 5,
};
for (const [i, name] of [
  "青年建筑师交流会",
  "供应链协作论坛",
  "光学测量专题研讨会",
  "江南书业年会",
  "城市更新案例分享会",
  "交通规划春季论坛",
  "智能制造圆桌会",
  "国际博物馆教育论坛",
  "长三角材料科学峰会",
  "浦江设计周 · 城市与公共空间论坛",
].entries())
  await a.cmd("会议", {
    ...meeting,
    name,
    venue: ["浦东展览馆", "西岸艺术中心", "临港会展中心", "滨江国际会议中心"][
      i % 4
    ],
    enabled: i === 4 ? 0 : 1,
    capacity: 60 + i * 20,
    ...(i === 2 ? { opens: date(1) + "T08:00" } : {}),
  });
console.log("seed", checks);
