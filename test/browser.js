import { chromium } from "playwright";
import { base, env } from "./client.js";
import assert from "node:assert/strict";
import { mkdirSync } from "node:fs";
mkdirSync("review/screens", { recursive: true });
const browser = await chromium.launch({
  channel: process.env.CHANNEL || "msedge",
});
console.log(browser.version());
const p = await browser.newPage({ locale: "zh-CN" });
p.setDefaultTimeout(6000);
p.on("pageerror", (e) => console.log("ERROR", e.message));
const btn = (name, root = p) => root.getByRole("button", { name, exact: true });
const shot = async (name) => {
  await p.screenshot({ path: "review/screens/" + name + ".png" });
  assert(
    await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    name,
  );
};
async function login(id = "admin", pass = env.ADMIN_PASSWORD, staff = true) {
  await p.goto(base + (staff ? "/admin.html" : "/"));
  await p.getByLabel("账号").fill(id);
  await p.getByLabel("密码").fill(pass);
  await btn("登录").click();
  await btn("查询").waitFor();
}
const screen = (w) =>
  p.setViewportSize({
    width: w,
    height: { 1440: 900, 1366: 768, 390: 844, 360: 800 }[w] || 850,
  });
try {
  await login();
  for (const w of [1440, 390]) {
    await screen(w);
    await btn("下一页").click();
    await btn("青年建筑师交流会").waitFor();
    await p.getByLabel("关键词").fill("浦江设计");
    await p.getByLabel("关键词").press("Enter");
    await p.locator(".pager").filter({ hasText: "共 1 条" }).waitFor();
    await btn("详情").first().click();
    let drawer = p.locator(".record-drawer");
    await btn("编辑", drawer).click();
    let venue = p
      .locator(".editor label")
      .filter({ hasText: "地点" })
      .locator("input");
    await venue.fill(w === 1440 ? "西岸艺术中心 · A厅" : "西岸艺术中心");
    await btn("保存").click();
    await drawer
      .getByText(w === 1440 ? "西岸艺术中心 · A厅" : "西岸艺术中心", {
        exact: true,
      })
      .waitFor();
    await btn("关闭详情").click();
    await btn("重置").click();
    await btn("下一页").isEnabled();
    await p.locator(".pager").filter({ hasText: "共 10 条" }).waitFor();
    await shot("pilot" + w);
    console.log("pilot passed", w);
  }
  const enter = async (name) => {
    await screen(1440);
    await p.locator("nav").getByRole("button", { name }).click();
    await p.locator(".pager").waitFor();
  };
  const open = async () => {
    await btn("详情").first().click();
    await btn("关闭详情").waitFor();
  };
  const close = async () => {
    await btn("关闭详情").click();
    await p.locator(".record-drawer").waitFor({ state: "hidden" });
  };
  const sizes = [1440, 1366, 768, 721, 720, 421, 420, 390, 360, 320];
  async function matrix(prefix) {
    for (const w of sizes) {
      await screen(w);
      await p.evaluate(() => window.scrollTo(0, 0));
      await shot(prefix + w);
      await open();
      await p.locator(".record-drawer .tier").first().waitFor();
      await shot(prefix + "detail" + w);
      await close();
      console.log(prefix, w);
    }
  }
  await enter("会议管理");
  await matrix("desk");
  await screen(390);
  await btn("编辑").first().click();
  await shot("edit");
  await p.route(
    "**/api/command",
    (route) =>
      route.fulfill({
        status: 409,
        json: { message: "会议已变更，请重新打开" },
      }),
    { times: 1 },
  );
  await btn("保存").click();
  await p.getByText("会议已变更，请重新打开").waitFor();
  await shot("conflict");
  assert.equal(
    await p.locator(".editor input").first().inputValue(),
    "浦江设计周 · 城市与公共空间论坛",
  );
  await btn("取消").click();
  await p.route(
    "**/api/page?*",
    (route) => route.fulfill({ status: 503, json: { message: "数据库繁忙" } }),
    { times: 1 },
  );
  await btn("刷新").click();
  await btn("重试").waitFor();
  await shot("retry");
  await btn("重试").click();
  await p.locator(".pager").waitFor();
  for (const [k, file] of Object.entries({
    费用票档: "tiers",
    嘉宾档案: "guests",
    分日议程: "agenda",
    报名名单: "bookings",
    候补名单: "wait",
    渠道业绩: "channels",
    每日统计: "daily",
    收支流水: "ledger",
    退款台账: "returns",
    站内通知: "inbox",
    账号管理: "accounts",
    操作日志: "audit",
  })) {
    await enter(k);
    await shot(file);
    if (await btn("导出 Excel").count()) {
      const event = p.waitForEvent("download");
      await btn("导出 Excel").click();
      let dl = await event;
      const { unzipSync, strFromU8 } = await import("fflate");
      const { readFileSync } = await import("node:fs");
      let xml = strFromU8(
        unzipSync(readFileSync(await dl.path()))["xl/worksheets/sheet1.xml"],
      );
      let count = xml.split("<row>").length - 2;
      assert(count > 0);
      console.log("xlsx", file, count);
    }
    if (file === "channels") {
      await open();
      await p.locator(".ticket img").waitFor();
      await shot("poster");
      await close();
    }
    await screen(360);
    await shot(file + "360");
  }
  assert(
    await p.evaluate(async () => {
      await document.fonts.load("14px NextIcon");
      await document.fonts.load("14px WindIcon");
      return (
        document.fonts.check("14px NextIcon") &&
        document.fonts.check("14px WindIcon")
      );
    }),
  );
  await btn("退出").click();
  const { password } = await import("./client.js");
  await login("guest02", password, false);
  await p.locator(".pager").waitFor();
  await matrix("guest");
  await screen(390);
  await open();
  await p.locator(".tier button").first().click();
  await p.getByLabel("姓名").fill("周宁");
  await p.getByLabel("电话").fill("10000000005");
  await p.getByLabel("单位").fill("江岸工作室");
  await p.locator(".editor select").last().selectOption({ label: "素食" });
  await shot("apply");
  await btn("确认报名").click();
  await p.locator(".ticket img").waitFor();
  await shot("ticket");
  const code = await p.locator(".ticket p").last().textContent();
  assert.equal(code.trim().length, 36);
  const qr = await p.locator(".ticket img").screenshot();
  const scanner = await browser.newPage({
    viewport: { width: 390, height: 844 },
  });
  scanner.setDefaultTimeout(9000);
  await scanner.goto(base + "/admin.html");
  await scanner.getByLabel("账号").fill("gate01");
  await scanner.getByLabel("密码").fill(password);
  await btn("登录", scanner).click();
  await btn("扫码签到", scanner).click();
  await scanner
    .locator("input[type=file]")
    .setInputFiles({ name: "pass.png", mimeType: "image/png", buffer: qr });
  await scanner.waitForFunction(
    () =>
      document.querySelector(".editor input[type=text]")?.value.length === 36,
  );
  assert.equal(
    await scanner.locator(".editor input[type=text]").inputValue(),
    code.trim(),
  );
  await btn("签到", scanner).click();
  await scanner.getByText("已签到，可继续验下一张票").waitFor();
  await scanner.screenshot({ path: "review/screens/gate.png" });
  await scanner.close();
  console.log("QR decode and check-in passed");
  await p
    .locator(".record-drawer")
    .getByText("已签到", { exact: true })
    .first()
    .waitFor({ timeout: 12000 });
  await shot("checked");
  await close();
  await btn("菜单").click();
  await shot("menu");
  await btn("退出").click();
  console.log("UI passed");
} catch (e) {
  await p.screenshot({ path: "review/screens/fail.png" });
  throw e;
} finally {
  await browser.close();
}
