[中文](README.md) | [English](README.en.md)

# ConferenceDesk · 知华会议报名管理系统

[知华科技 · ZhuaTech](https://www.zhuatech.cn/) · 上海如静知华信息科技有限公司 · v1.0.0 · Spring Boot 4.0.7 · Vue 3 · MySQL 8.4

会务人员为每场会议设置票档限额、嘉宾和分会场议程。参会者按人数填资料，满员可候补。现场核销整单电子票，财务按渠道核对报名、退款与佣金。

**商业授权与定制开发** · WeChat zhuatech / zhuatech2 · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

[部署与操作手册](docs/operations.md) · [非商用许可](LICENSE)

![会议管理](docs/images/desk1440.png)

## 本机部署

准备 Node.js 24.19 与 Docker Compose v2。初始化脚本只创建一次私有配置。在[后台](http://127.0.0.1:4450/admin.html)使用 admin 及 .env 中的 ADMIN_PASSWORD 登录，改密后创建参会者账号，另开会话访问[参会入口](http://127.0.0.1:4450/)。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Spring Boot、Flyway 与 MySQL 持久化报名、余额、退款、佣金与审计。NGINX 同源提供 Vue 双端。支付退款只使用内部储值，渠道结算只登记账务，通知只到站内。未接微信、短信、银行、实名认证或门禁。[持续集成](.github/workflows/check.yml)在独立空库执行[接口及浏览器回归](test)。

## 实测界面

### 报名名单

![报名名单](docs/images/bookings.png)

### 分会场议程

![分会场议程](docs/images/agenda.png)

### 渠道业绩

![渠道业绩](docs/images/channels.png)

### 每日统计

![每日统计](docs/images/daily.png)

| 手机工作台 | 嘉宾议程 | 参会人信息 |
| --- | --- | --- |
| ![手机工作台](docs/images/desk390.png) | ![嘉宾议程](docs/images/guestdetail390.png) | ![参会人信息](docs/images/apply.png) |

| 电子票 | 扫码签到 | 签到结果 |
| --- | --- | --- |
| ![电子票](docs/images/ticket.png) | ![扫码签到](docs/images/gate.png) | ![签到结果](docs/images/checked.png) |

[票档](docs/images/tiers.png) · [嘉宾档案](docs/images/guests.png) · [候补名单](docs/images/wait.png) · [退款台账](docs/images/returns.png) · [收支流水](docs/images/ledger.png) · [站内通知](docs/images/inbox.png) · [账号权限](docs/images/accounts.png) · [操作日志](docs/images/audit.png) · [手机编辑](docs/images/edit.png) · [编辑冲突](docs/images/conflict.png) · [重试](docs/images/retry.png) · [手机名单](docs/images/bookings360.png) · [参会入口](docs/images/guest1440.png)

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-conferencedesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
