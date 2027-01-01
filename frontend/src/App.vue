<script setup>
import QRCode from "qrcode";
import { download } from "./excel";
import { money, roles, menus, actions } from "./model";
import { onBeforeUnmount, ref, computed, onMounted, nextTick } from "vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  forms,
  choices,
  columns,
  titles,
  states,
  defaults,
  name,
  show,
  type,
} from "./model";
const staff = location.pathname.includes("admin"),
  user = ref(),
  ready = ref(false),
  login = ref(""),
  password = ref(""),
  menu = ref(false);
const kind = ref("会议"),
  rows = ref([]),
  page = ref(1),
  total = ref(0),
  draft = ref(""),
  filter = ref(""),
  applied = ref({}),
  loading = ref(false),
  error = ref(""),
  feedback = ref("");
const selected = ref(),
  editor = ref(),
  operation = ref(""),
  form = ref({}),
  busy = ref(false),
  failure = ref("");
const admin = computed(() => user.value?.kind === "admin"),
  nav = computed(() => menus[user.value?.kind] || []);
const title = computed(() =>
    kind.value === "会议" && !staff
      ? "可报名会议"
      : titles[kind.value] || kind.value,
  ),
  cols = computed(() => columns[kind.value].split(" ")),
  editKeys = computed(
    () =>
      forms[operation.value]
        ?.split(" ")
        .filter(
          (k) =>
            k &&
            (operation.value !== "账号" ||
              k !== "mid" ||
              form.value.kind === "gate"),
        ) || [],
  );
let epoch = 0;
const invite = new URLSearchParams(location.search);
const program = ref(),
  qr = ref(""),
  share = ref(""),
  issue = ref(""),
  options = ref({}),
  scope = ref(""),
  ticket = ref(),
  hint = ref("");
const customs = computed(
  () => selected.value?.fields?.split("；").map((v) => v.split("|")) || [],
);
const amount = computed(
  () => (ticket.value?.price || 0) * (Number(form.value.qty) || 0),
);
const remaining = (t) =>
  Math.min(t.remaining, selected.value.capacity - selected.value.taken);
function allMeetings() {
  invite.delete("mid");
  invite.delete("token");
  history.replaceState(null, "", "/");
  go("会议");
}
async function exportList() {
  try {
    const data = await api(
      "page?" + new URLSearchParams({ ...applied.value, export: true }),
    );
    download(kind.value, title.value, data.rows);
  } catch (e) {
    error.value = e.message;
  }
}
let detail = 0;
async function view(r) {
  const request = ++detail;
  selected.value = r;
  issue.value = "";
  program.value = null;
  qr.value = "";
  share.value = "";
  const k = kind.value;
  try {
    if (k === "会议") {
      const data = await api(
        "program/" +
          r.id +
          "?" +
          new URLSearchParams({ token: invite.get("token") || "" }),
      );
      if (request !== detail) return;
      program.value = data;
    }
    let value = k === "我的报名" ? r.code : null;
    if ((k === "会议" && admin.value) || k === "渠道") {
      const params = new URLSearchParams({ mid: r.mid || r.id });
      if (r.token) params.set("token", r.token);
      value = location.origin + "/?" + params;
      share.value = value;
    }
    if (value) {
      let data = await QRCode.toDataURL(value, { width: 260, margin: 3 });
      if (request === detail) qr.value = data;
    }
  } catch (e) {
    if (request === detail) issue.value = e.message;
  }
}
function book(t) {
  ticket.value = t;
  edit("报名");
}
async function detect(e) {
  try {
    const target = form.value;
    const f = e.target.files[0];
    if (!f || f.size > 12000000) throw Error();
    const { default: decode } = await import("jsqr");
    const image = await createImageBitmap(f);
    const scale = Math.min(1, 1800 / Math.max(image.width, image.height));
    const canvas = document.createElement("canvas");
    const w = (canvas.width = Math.round(image.width * scale)),
      h = (canvas.height = Math.round(image.height * scale));
    const ctx = canvas.getContext("2d");
    ctx.drawImage(image, 0, 0, w, h);
    image.close();
    const data = decode(ctx.getImageData(0, 0, w, h).data, w, h)?.data;
    if (!data || !/^[0-9a-f-]{36}$/.test(data)) throw Error();
    target.code = data;
    failure.value = "";
  } catch {
    failure.value = "未能识别，请输入票码";
  } finally {
    e.target.value = "";
  }
}
function poster() {
  window.print();
}
let timer = setInterval(async () => {
  if (
    user.value &&
    kind.value === "我的报名" &&
    selected.value?.code &&
    !operation.value &&
    !document.hidden
  ) {
    let s = selected.value;
    try {
      const data = await api(
        "page?" + new URLSearchParams({ ...applied.value, page: page.value }),
      );
      if (s !== selected.value) return;
      if (!data.rows.some((r) => r.id === s.id && r.state === s.state))
        await load();
    } catch {
      issue.value = "同步失败，请刷新核对";
    }
  }
}, 5000);
onBeforeUnmount(() => clearInterval(timer));

function clear() {
  epoch++;
  options.value = {};
  program.value = null;
  scope.value = "";
  detail++;
  user.value = null;
  rows.value = [];
  selected.value = null;
  editor.value?.close();
  form.value = {};
  password.value = "";
  error.value = "";
  feedback.value = "";
  menu.value = false;
  loading.value = false;
}
async function api(path, data) {
  const response = await fetch("/api/" + path, {
    method: data ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-ConferenceDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: data ? JSON.stringify(data) : undefined,
    signal: AbortSignal.timeout(20000),
  });
  const result = await response.json().catch(() => null);
  if (response.status === 401 && user.value) clear();
  if (!response.ok || !result)
    throw Error(result?.message || "请求未完成，请刷新核对");
  return result;
}
async function auth() {
  busy.value = true;
  try {
    user.value = await api("login", {
      login: login.value,
      password: password.value,
      mode: staff ? "staff" : "customer",
    });
    password.value = "";
    await go(nav.value[0]);
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function logout() {
  try {
    await api("logout", {});
    clear();
  } catch (e) {
    error.value = e.message;
  }
}
onMounted(async () => {
  try {
    let v = (await api("session")).user;
    if (staff !== (v.kind === "customer")) {
      user.value = v;
      await go(nav.value[0]);
    }
  } catch {
    clear();
  } finally {
    ready.value = true;
  }
});
function go(k) {
  scope.value = k === "会议" && !staff ? invite.get("mid") || "" : "";
  kind.value = k;
  menu.value = false;
  selected.value = null;
  feedback.value = "";
  return reset();
}
function reset() {
  feedback.value = "";
  if (staff) scope.value = "";
  draft.value = "";
  filter.value = "";
  return search();
}
function search() {
  applied.value = {
    kind: kind.value,
    q: draft.value,
    state: filter.value,
    mid: scope.value || 0,
  };
  return load(1);
}
async function load(n = page.value) {
  let id = ++epoch;
  loading.value = true;
  error.value = "";
  try {
    const [data, opts] = await Promise.all([
      api("page?" + new URLSearchParams({ ...applied.value, page: n })),
      api("options"),
    ]);
    if (id !== epoch) return;
    if (n > 1 && !data.rows.length) return load(n - 1);
    options.value = opts;
    rows.value = data.rows.map(normalize);
    page.value = n;
    total.value = data.total;
    if (selected.value) {
      const r = rows.value.find((r) => r.id === selected.value.id);
      if (r) view(r);
      else selected.value = null;
    }
  } catch (e) {
    if (epoch === id) error.value = e.message;
  } finally {
    if (epoch === id) loading.value = false;
  }
}
function normalize(r) {
  for (let k of Object.keys(r))
    if (r[k] && type(k).startsWith("date"))
      r[k] = String(r[k]).slice(0, type(k) === "date" ? 10 : 16);
  return r;
}

async function edit(op, r = {}) {
  hint.value = "";
  operation.value = op;
  failure.value = "";
  form.value = {
    ...defaults,
    mid: scope.value || options.value.mid?.[0]?.id,
    ...r,
  };
  if (op === "票档" && r.id) form.value.price = r.price / 100;
  if (op === "报名") form.value = { qty: 1, request_id: crypto.randomUUID() };
  if (op === "充值") form.value.amount = "";
  if (op === "扫码" && options.value.mid?.length > 1 && !scope.value)
    form.value.mid = "";
  await nextTick();
  editor.value.showModal();
}
async function save() {
  if (busy.value) return;
  busy.value = true;
  failure.value = "";
  hint.value = "";
  try {
    let d = { op: operation.value };
    if (form.value.mid) d.mid = form.value.mid;
    for (let k of [...editKeys.value, "id", "revision"])
      if (form.value[k] != null) d[k] = String(form.value[k]);
    if (d.op === "报名") {
      const m = selected.value;
      Object.assign(d, form.value, {
        mid: m.id,
        tid: ticket.value.id,
        revision: m.revision,
        price: ticket.value.price / 100,
        token: invite.get("token") || "",
        intent: +form.value.qty > remaining(ticket.value) ? "wait" : "buy",
      });
    }
    const saved = await api("command", d);
    if (d.op === "扫码") {
      hint.value = "已签到，可继续验下一张票";
      form.value.code = "";
      editor.value.querySelector('input[type="text"]')?.focus();
      await load();
      return;
    }
    editor.value.close();
    if (d.op === "改密") {
      clear();
      return;
    }
    feedback.value = "已保存";
    if (d.op === "报名") {
      await go("我的报名");
      const target = rows.value.find((r) => r.id === saved.id);
      if (target) view(target);
    } else await load();
  } catch (e) {
    failure.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function picture(e) {
  const file = e.target.files[0];
  if (!file) return;
  if (file.size > 2097152) {
    failure.value = "图片超过 2 MB";
    e.target.value = "";
    return;
  }
  const target = form.value;
  const reader = new FileReader();
  reader.onload = () => (target.cover = reader.result.split(",")[1]);
  reader.readAsDataURL(file);
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-menu next-medium"></i>
    </button>
    <a
      class="brand"
      href="https://www.zhuatech.cn/"
      target="_blank"
      rel="noopener"
      >知华科技<span>会议报名管理系统</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="edit('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
  </header>
  <main v-if="!ready" class="login-page">正在加载…</main>
  <main v-else-if="!user" class="login-page">
    <form class="login-content" @submit.prevent="auth">
      <h1>{{ staff ? "会务工作台" : "会议报名" }}</h1>
      <label
        >账号<input
          v-model.trim="login"
          required
          autocomplete="username" /></label
      ><label
        >密码<input
          v-model="password"
          required
          type="password"
          autocomplete="current-password"
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button
      ><a :href="staff ? '/' : '/admin.html'">{{
        staff ? "参会者登录" : "会务人员登录"
      }}</a>
    </form>
  </main>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false"></div>
    <nav class="sidebar" :class="{ open: menu }">
      <h2>{{ staff ? "会务工作台" : "参会服务" }}</h2>
      <button
        v-for="k in nav"
        :key="k"
        :class="{ active: k === kind }"
        @click="go(k)"
      >
        {{ k === "会议" && !staff ? "会议列表" : titles[k] || k
        }}{{
          k === "通知" && options.unread ? " (" + options.unread + ")" : ""
        }}
      </button>
      <p v-if="!staff" class="wallet">
        储值余额 {{ show(options, "balance") }}
      </p>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(nav[0])">工作台</button> / {{ title }}
      </div>
      <div class="heading">
        <h1>{{ title }}</h1>
        <div class="action-bar">
          <button
            v-if="
              admin &&
              ['会议', '票档', '议程', '嘉宾', '渠道', '账号'].includes(kind)
            "
            class="primary"
            @click="edit(kind)"
          >
            新建{{ kind }}</button
          ><template v-if="kind === '报名'"
            ><button v-if="admin" @click="edit('随机分组')">随机分组</button
            ><button v-if="admin" @click="edit('群发')">群发通知</button
            ><button class="primary" @click="edit('扫码')">
              扫码签到
            </button></template
          ><button
            v-if="!staff && kind === '会议' && scope"
            @click="allMeetings"
          >
            全部会议
          </button>
        </div>
      </div>
      <form class="filters" @submit.prevent="search">
        <input
          v-model="draft"
          :placeholder="kind === '会议' ? '会议名称或地点' : '关键词'"
          aria-label="关键词"
        /><select
          v-if="staff && !['会议', '嘉宾', '账号', '审计'].includes(kind)"
          v-model="scope"
          aria-label="筛选会议"
        >
          <option value="">全部会议</option>
          <option v-for="item in options.mid" :key="item.id" :value="item.id">
            {{ item.name }}
          </option></select
        ><select v-if="states[kind]" v-model="filter" aria-label="状态">
          <option value="">全部状态</option>
          <option v-for="v in states[kind]" :key="v">{{ v }}</option></select
        ><button class="primary">查询</button
        ><button type="button" @click="reset">重置</button>
        <div class="spacer"></div>
        <button type="button" @click="load()">刷新</button
        ><button
          v-if="
            admin &&
            ['报名', '候补', '流水', '统计', '退款台账', '渠道'].includes(kind)
          "
          type="button"
          @click="exportList"
        >
          导出 Excel
        </button>
      </form>
      <p v-if="feedback" role="status">{{ feedback }}</p>
      <div v-if="error" role="alert">
        {{ error }} <button @click="load()">重试</button>
      </div>
      <div v-else-if="loading" class="loading">正在加载…</div>
      <div v-else-if="!rows.length" class="empty">
        {{ applied.q || applied.state ? "未找到匹配记录" : "暂无记录" }}
        <button class="link" @click="reset">重置条件</button>
      </div>
      <template v-else>
        <div class="desktop-record-table">
          <table>
            <thead>
              <tr>
                <th
                  v-for="c in cols"
                  :class="{ number: money.includes(c) }"
                  :key="c"
                >
                  {{ name(c) }}
                </th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in rows" :key="r.id">
                <td
                  v-for="(c, i) in cols"
                  :class="{ number: money.includes(c) }"
                  :key="c"
                >
                  <template v-if="!i"
                    ><button class="link name" @click="view(r)">
                      {{ show(r, c) }}
                    </button>
                    <div class="code-line">
                      {{
                        r.serial_no || "No. " + String(r.id).padStart(5, "0")
                      }}
                    </div></template
                  ><StatusText
                    v-else-if="c === 'state'"
                    :text="show(r, c)"
                  /><template v-else>{{ show(r, c) }}</template>
                </td>
                <td>
                  <div class="row-actions">
                    <button class="link" @click="view(r)">详情</button
                    ><button
                      v-if="
                        admin &&
                        ['会议', '票档', '议程', '嘉宾', '渠道'].includes(kind)
                      "
                      class="link"
                      @click="edit(kind, r)"
                    >
                      编辑
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mobile-record-list">
          <article v-for="r in rows" :key="r.id">
            <div class="mobile-record-heading">
              <button class="link name" @click="view(r)">
                {{ show(r, cols[0]) }}</button
              ><StatusText v-if="r.state" :text="r.state" />
            </div>
            <p class="summary">
              <span
                v-for="c in cols.slice(1).filter((c) => c !== 'state')"
                :key="c"
                >{{ show(r, c) }}{{ c === "qty" ? " 人" : "" }}</span
              >
            </p>
            <div class="row-actions">
              <small>{{
                r.serial_no || "No. " + String(r.id).padStart(5, "0")
              }}</small>
              <div class="spacer"></div>
              <button class="link" @click="view(r)">详情</button
              ><button
                v-if="
                  admin &&
                  ['会议', '票档', '议程', '嘉宾', '渠道'].includes(kind)
                "
                class="link"
                @click="edit(kind, r)"
              >
                编辑
              </button>
            </div>
          </article>
        </div>
        <div class="pager">
          共 {{ total }} 条<button
            :disabled="page === 1"
            @click="load(page - 1)"
          >
            上一页</button
          >{{ page }} / {{ Math.ceil(total / 8)
          }}<button :disabled="page * 8 >= total" @click="load(page + 1)">
            下一页
          </button>
        </div>
      </template>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="selected"
      :title="show(selected, cols[0])"
      @close="selected = null"
    >
      <div class="detail-context">
        <span>{{ title }} / #{{ selected.id }}</span
        ><StatusText v-if="selected.state" :text="selected.state" />
      </div>
      <div class="action-bar">
        <button
          v-for="op in actions(kind, selected, admin)"
          :key="op"
          @click="edit(op === '编辑' ? kind : op, selected)"
        >
          {{ op }}
        </button>
      </div>
      <p v-if="issue" role="alert">
        {{ issue }} <button @click="view(selected)">重试</button>
      </p>
      <p v-if="feedback" role="status">{{ feedback }}</p>
      <div v-if="qr" class="ticket">
        <div>
          <h2>{{ selected.meeting || selected.name }}</h2>
          <p v-if="share">
            {{ selected.token ? selected.name + " · 渠道报名" : "扫码报名" }} ·
            {{ selected.starts?.slice(0, 10) || "" }} {{ selected.venue }}
          </p>
          <p v-else>
            {{ selected.tier }} · {{ selected.qty }} 人 ·
            {{ selected.group_name || "未分组" }}
          </p>
          <strong v-if="selected.serial_no"
            >No. {{ selected.serial_no }}</strong
          >
          <p>{{ share || selected.code }}</p>
          <button @click="poster">
            {{ share ? "打印海报" : "打印电子票" }}
          </button>
        </div>
        <img :src="qr" :alt="share ? '报名二维码' : '签到二维码'" />
      </div>
      <template v-if="kind === '会议'">
        <img
          v-if="+selected.image"
          class="cover"
          :src="'/api/cover/' + selected.id"
          alt="报名须知封面"
        />
        <p class="brief">
          {{ selected.starts }} 至 {{ selected.ends }} · {{ selected.venue }}
        </p>
        <p class="brief">{{ selected.notice }}</p>
        <template v-if="program">
          <h3>费用票档 {{ program.channel ? " · " + program.channel : "" }}</h3>
          <div v-for="t in program.tiers" :key="t.id" class="tier">
            <div>
              {{ t.name }}
              <p>
                {{ t.price ? show(t, "price") + " / 人" : "免费" }} ·
                {{ t.enabled ? "余 " + remaining(t) + " 席" : "暂停" }}
              </p>
            </div>
            <button
              v-if="
                !staff &&
                t.enabled &&
                ['报名中', '已满'].includes(selected.state) &&
                (remaining(t) > 0 || selected.queue_on)
              "
              class="primary"
              @click="book(t)"
            >
              {{ remaining(t) > 0 ? "报名" : "候补" }}
            </button>
          </div>
          <p v-if="!program.tiers.length">未设置票档</p>
          <h3 v-if="program.agenda.length">会议议程</h3>
          <template v-for="(slot, j) in program.agenda" :key="j">
            <h4
              v-if="
                slot.begins.slice(0, 10) !==
                program.agenda[j - 1]?.begins.slice(0, 10)
              "
            >
              {{ slot.begins.slice(0, 10) }}
            </h4>
            <div class="session">
              <span
                >{{ slot.begins.slice(11, 16) }} –
                {{ slot.finishes.slice(11, 16) }} · {{ slot.hall }}</span
              ><strong>{{ slot.name }}</strong>
              <p>{{ slot.speaker }} · {{ slot.job }}</p>
              <small>{{ slot.bio }}</small>
            </div>
          </template></template
        ></template
      >

      <div class="details-grid">
        <template
          v-for="k in Object.keys(selected).filter(
            (k) =>
              name(k) &&
              selected[k] != null &&
              !['code', 'mid', 'gid', 'partner', 'state', 'id'].includes(k) &&
              (staff ||
                ![
                  'fields',
                  'enabled',
                  'digits',
                  'first_no',
                  'display_mode',
                ].includes(k)),
          )"
          :key="k"
          ><div class="muted">{{ name(k) }}</div>
          <div>{{ show(selected, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="editor"
      class="editor"
      @close="
        operation = '';
        form = {};
      "
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="save">
        <h2>
          {{ operation === "报名" ? "填写报名信息" : operation }}
          {{ form.id ? "#" + form.id : "" }}
        </h2>
        <div class="editor-body" :key="operation + String(form.id)">
          <label v-for="k in editKeys" :key="k"
            ><span>{{ name(k) }}</span>
            <select
              v-if="['mid', 'partner', 'gid'].includes(k)"
              v-model="form[k]"
              required
              :disabled="!!form.id"
            >
              <option v-for="v in options[k]" :key="v.id" :value="v.id">
                {{ v.name }}
              </option></select
            ><select v-else-if="k === 'kind'" v-model="form[k]" required>
              <option
                v-for="v in ['customer', 'gate', 'partner']"
                :key="v"
                :value="v"
              >
                {{ roles[v] }}
              </option>
            </select>
            <input
              v-else-if="['old', 'password'].includes(k)"
              v-model="form[k]"
              required
              type="password"
              minlength="10"
              autocomplete="new-password" />
            <select v-else-if="choices[k]" v-model="form[k]" required>
              <option v-for="(v, i) in choices[k]" :key="i" :value="i">
                {{ v }}
              </option>
            </select>
            <input
              v-else-if="k === 'cover'"
              type="file"
              accept="image/png,image/jpeg"
              @change="picture" />
            <input
              v-else
              v-model="form[k]"
              :type="type(k)"
              :required="
                !['notice', 'fields'].includes(k) &&
                !(operation === '群发' && k === 'group_name')
              "
              :placeholder="
                k === 'fields' ? '单位；餐食|普通|素食' : ''
              " /></label
          ><template v-if="operation === '报名'">
            <fieldset
              v-for="j in Math.min(20, Math.max(0, Math.floor(+form.qty || 0)))"
              :key="j"
            >
              <legend>参会人 {{ j }}</legend>
              <label
                >姓名<input
                  v-model="form['person' + (j - 1)]"
                  required
                  maxlength="32" /></label
              ><label
                >电话<input
                  v-model="form['phone' + (j - 1)]"
                  required
                  type="tel"
                  maxlength="16"
              /></label>
            </fieldset>
            <label v-for="(field, j) in customs" :key="field[0] + j"
              ><span>{{ field[0] }}</span
              ><input
                v-if="field.length === 1"
                v-model="form['f' + j]"
                maxlength="80"
                required
              /><select v-else v-model="form['f' + j]" required>
                <option v-for="v in field.slice(1)" :key="v">{{ v }}</option>
              </select></label
            >
            <p>
              {{ ticket.name }} ·
              {{
                +form.qty > remaining(ticket)
                  ? "名额不足，开启候补时先排队，转正时付款"
                  : "有余位时直接报名"
              }}
              · 储值扣款 {{ show({ amount }, "amount") }}，余额
              {{ show(options, "balance") }}
            </p>
          </template>
          <template v-if="operation === '扫码'"
            ><label
              ><span>拍照识码</span
              ><input
                type="file"
                accept="image/*"
                capture="environment"
                @change="detect"
            /></label>
            <p role="status">{{ hint }}</p></template
          >
          <p v-if="operation === '账号'">
            账号用 3 至 32 位字母、数字、下划线或短横线，密码至少 10 位。
          </p>
          <p v-if="operation === '会议'">
            时间按北京时间填写。自定义项用中文分号分隔，可设 5 项，选项用 |
            分隔。
          </p>
          <p v-if="operation === '随机分组'">
            将按订单重新分组，覆盖已有分组。
          </p>
          <p v-if="operation === '群发'">
            向本场正式报名者发送站内通知，分组留空发送全场。
          </p>
          <p v-if="!forms[operation]">
            {{ form.meeting || form.label }} {{ form.serial_no }} ·
            {{ operation }} {{ form.amount ? show(form, "amount") : "" }}
            {{
              operation === "结算"
                ? "仅登记佣金 " + show(form, "commission")
                : operation === "取消"
                  ? "将释放名额，已收费用退回储值"
                  : operation === "冻结"
                    ? "该账号将无法继续登录"
                    : ""
            }}
          </p>
        </div>
        <div class="bar">
          <p v-if="failure" role="alert">{{ failure }}</p>
          <button class="primary" :disabled="busy">
            {{
              operation === "报名"
                ? "确认报名"
                : operation === "扫码"
                  ? "签到"
                  : !forms[operation]
                    ? "确认" + operation
                    : "保存"
            }}</button
          ><button type="button" :disabled="busy" @click="editor.close()">
            取消
          </button>
        </div>
      </form>
    </dialog>
  </template>
</template>
