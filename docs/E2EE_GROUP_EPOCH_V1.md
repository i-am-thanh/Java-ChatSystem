# GROUP_EPOCH_V1 — TV2, 09/12/2026

Đây là E2EE giới hạn bằng primitive JCA/JCE Java 17, không phải MLS. BC MLS/mls-rs
không được thêm vào POM hoặc ứng dụng. Không có forward secrecy/PCS; thành viên có
khóa có thể sao chép nội dung. Threat model không bao gồm malware/admin trên máy,
swap/crash dump hoặc rollback toàn bộ backup hợp lệ của kho.

## Kho tự động Windows DPAPI — 13/12/2026

### Chạy thống nhất bằng config.properties — 16/12/2026

Server đọc `e2ee.server.enabled=true` từ AppConfig; cờ JVM `chat.e2ee.enabled`
nếu được truyền vẫn ưu tiên để bật/tắt tường minh. Thiếu cấu hình mặc định false.
Client đọc `e2ee.gui.enabled`, `e2ee.server.id`, `e2ee.vault.dir`; cờ JVM
`chat.e2ee.vaultDir` nếu có vẫn ưu tiên. Thiếu vault.dir dùng thư mục cũ trong user.home.
Không cần cờ JVM khi đã điền file; lệnh server/user/admin đều dùng `--config=config.properties`.

Kiểm chứng: `.local/unified-config-tests.log` có 10/10 PASS Java 17, không skip;
`.local/unified-config-gui.log` và `.local/e2ee-v2/unified-config-20261216/acceptance.log`
gate GUI PASS với server không truyền -Dchat.e2ee.enabled và client không truyền
-Dchat.e2ee.vaultDir; hai/ba UserApp restart/offline/đổi thành viên dùng config.
Đây là kiểm tra DB riêng, chưa chạy ghi/nghiệm thu GUI trên Supabase trong lượt này.

Config riêng trên máy đã được cập nhật theo yêu cầu Trang: bật server/client,
giữ nguyên deployment ID từ pilot và trỏ đến đúng thư mục vaults đã dùng. Không
di chuyển/ghi đè kho hoặc tạo thiết bị mới. Các giá trị DB/TLS/mail/LLM giữ nguyên;
config chứa secret vẫn bị Git ignore. config.example giữ các cờ false, không chứa
ID triển khai/thư mục riêng. AppConfig và điểm đăng ký Phase1Application cần Thành
review; thay Settings/vault path trong ClientRuntime cần Vy review.

> Cập nhật giao diện: phần bảo mật hiện ở Cài đặt → Bảo mật; chi tiết chỉ mở khi
> bấm Nâng cao. Không còn nút Bảo mật E2EE dưới avatar hoặc trong menu hội thoại.
> Các ảnh và mô tả UI cũ bên dưới là bằng chứng lịch sử, không phải giao diện hiện tại.

### Mốc tinh gọn giao diện bảo mật

- Settings entry giữ phong cách sidebar; không đổi hành động mở Hồ sơ của Vy.
  Màn Bảo mật mặc định là summary nhỏ, không thấy file/password/fingerprint/UUID
  hoặc danh sách tác vụ. Chỉ Nâng cao mới mở công cụ; chỉ thiếu kho với device đã
  đăng ký mới hiện hướng dẫn chuyển kho cũ. Thiết bị sẵn sàng không hiện form đó.
- Không chạy network reload tác vụ khi chỉ mở summary nên không có trạng thái
  “Đang xử lý…” vô nghĩa. Callback kiểm session/lifecycle; đóng dialog hủy listener.
- Quản lý nhóm tải yêu cầu E2EE_LEAVE_LIST trên worker, đối chiếu cryptoGroupId
  qua CONVERSATION_LIST hiện có, lọc đúng nhóm (không theo tên). Hiển thị tên người
  muốn rời và Xác nhận; server tiếp tục kiểm approver/membership/epoch khi rotate.
  Người tiếp quản là MEMBER vẫn duyệt được nếu server chỉ định; không cấp quyền
  từ client role. Không đổi API/schema/dispatcher.
- PendingGroupLeave chỉ biểu diễn một request đã được nhận, không phải đã rời:
  GUI đóng hộp xác nhận, báo trạng thái chờ và giữ quyền hiện tại đến khi server
  hoàn tất. Không sửa DAO hoặc nghiệp vụ auth/social/admin.
- Gate `.local/security-ux-gui-gate.log` và
  `.local/e2ee-v2/security-ux-20261213/acceptance.log` PASS bằng ServerApp và các
  UserApp JAR Java 17 độc lập + PostgreSQL 17 riêng. Assert mặc định không lộ ô
  kỹ thuật, không còn shortcut avatar, summary gọn; qua Nâng cao vẫn xác minh,
  chuyển kho cũ, xử lý conflict; duyệt LEAVE ngay trong Group Management, chuyển
  quyền nguyên tử và người rời không giải mã tin mới. Ảnh summary/leave request
  đã xem qua printAll; chưa nghiệm thu chuột thủ công.
- `.local/security-ux-regression.log`: 13/13 vault/TOFU/close PASS, không skip.
  Kiểm tra nhóm riêng: `.local/security-ux-groups-tests.log` có 12/12 PASS (tổng 25 test, không skip); package cuối:
  `.local/security-ux-package.log`. Sau gate chỉ chỉnh mô tả/ngắt luồng hướng dẫn,
  chiều cao summary và thông báo; không chạy lại toàn bộ test dự án.
- File của mốc UI: MainFrame, ChatPanel, SecuritySettingsPanel (mới), E2eeKeysDialog,
  GroupDialog, GroupBUS, RemoteChatData, UserAppProbe/EpochGuiAcceptance và ba docs
  contract. Vy review thay đổi điều hướng tối thiểu trong MainFrame. Local A03 và
  AI log giữ nguyên; không sửa SQL, không ghi thử Supabase, không commit/push.

Đây là hành vi hiện tại, thay mô tả mở kho thủ công trong các kết quả lịch sử dưới.
Người dùng mới đăng nhập bình thường rồi chỉ chọn E2EE khi tạo nhóm; không có dialog
mật khẩu kho hoặc fingerprint. Chế độ E2EE vẫn cố định khi tạo nhóm, không bật/tắt
giữa chừng và không chuyển nhóm legacy.

- ClientRuntime tự chuẩn bị trên worker sau LOGIN; không chặn EDT. MainFrame không
  tự mở màn khóa; Cài đặt → Bảo mật luôn truy cập được khi opt-in, kể cả chưa có nhóm.
  Màn này dành cho đối chiếu fingerprint, chuyển kho cũ và tác vụ nhóm nâng cao.
- Vault v2 vẫn AES-256-GCM/atomic write/ACL/khóa process như cũ. Khóa AES ngẫu nhiên
  32 byte được [DPAPI CurrentUser](https://learn.microsoft.com/en-us/windows/win32/api/dpapi/nf-dpapi-cryptprotectdata)
  bảo vệ, UI_FORBIDDEN, không machine scope. Dùng
  [JNA Platform 5.18.0 Crypt32Util](https://java-native-access.github.io/jna/5.18.0/javadoc/com/sun/jna/platform/win32/Crypt32Util.html),
  đóng gói native resource trong standalone JAR. Không viết thuật toán mật mã mới.
- File v2 chứa protectedKey (blob DPAPI), nonce, ciphertext/tag, protection và binding;
  không chứa mật khẩu hoặc khóa AES thô. Entropy DPAPI và AES AAD gắn public deployment
  ID + account. `e2ee.server.id` phải duy nhất, ổn định cho một server/database, giống
  nhau ở các client; không đổi khi đã có kho. Thiếu ID dừng E2EE với thông báo rõ.
- Chỉ tạo file mới khi chưa có file local và E2EE_DEVICE_GET own account trả
  KEY_NOT_FOUND. Lưu file bền vững trước DEVICE_REGISTER. Đã có device server nhưng
  thiếu kho: không tạo khóa mới. File hỏng/sai binding/DPAPI lỗi/OS không hỗ trợ:
  không ghi đè hoặc fallback. Lỗi chỉ chặn E2EE; chat plaintext vẫn có thể dùng.
- Kho cũ v1: Bảo mật E2EE → Thiết bị → chọn file/mật khẩu cũ → Chuyển kho cũ sang
  tự động. Kiểm đúng device đã đăng ký trước khi import; giữ toàn bộ identity,
  epochs/counters, pins/verifiedPins, inbox/outbox; không sửa source, không ghi đè
  target đã có. Những lần sau LOGIN tự mở v2. Không lấy mật khẩu đăng nhập để thử
  giải mã kho cũ, không tự thay thiết bị nếu mất toàn bộ khóa.
- Logout/đổi session hủy future đang chờ; late registration không gắn client vào
  session mới. Thông báo lỗi/ready được replay khi màn chat mount sau bootstrap.
- Ranh giới bảo vệ là tài khoản Windows: tiến trình/malware chạy dưới cùng profile
  không thuộc threat model. DPAPI không cô lập các tài khoản ChatSystem trước chủ
  cùng Windows profile. Chưa có tự phục hồi trên máy/profile Windows mới, đa thiết bị
  hoặc backup khóa có recovery PIN. Không dùng lại file backup cũ để tự gửi tiếp.

Kiểm chứng:

- `.local/automatic-vault-tests.log`: 11 test PASS; DPAPI thật và child Java 17 process
  mở lại không nhận mật khẩu; wrong binding/account, tamper, target không hợp lệ và
  import state giữ source. Đây không phải thử đăng nhập bằng một Windows user khác.
- `.local/automatic-vault-regression.log`: 39/39 PASS, không skip, Java 17 + PG17 riêng;
  thêm vault/TOFU/close, TLS request correlation, delivery/offline và heartbeat.
- `.local/automatic-vault-gui-gate.log`, `.local/e2ee-v2/automatic-vault-20261213/acceptance.log`:
  ServerApp và hai/ba UserApp JAR độc lập PASS qua Swing driver: LOGIN không prompt,
  chat, restart tự mở, missing vault chặn, chuyển v1 qua GUI giữ device/history/source,
  vault hỏng báo lỗi, offline, U10, ADD/REMOVE/LEAVE, epoch conflict và loại thành viên
  không giải mã được tin mới. Không kiểm chuột thủ công hoặc ghi thử trên Supabase.
- Sau gate, chỉnh thông báo thành viên thiếu thiết bị và hủy future khi logout;
  chạy hồi quy 39 test trên nguồn cuối. Package cuối ở `.local/automatic-vault-package.log`.
  Không chạy lại toàn bộ suite dự án. Không đổi schema/protocol wire hay handler server.

File bổ sung mốc tự động: `user/pom.xml`, `e2ee/WindowsKeyProtector`,
`LocalKeyVault`, `EpochClient`, `net/ClientRuntime`, `gui/group/E2eeKeysDialog`,
`gui/chat/ChatPanel`, `navigation/MainFrame`, `config.example.properties`;
test `AutomaticVaultTest`, `EpochAcceptance`, `EpochGuiAcceptance`, `UserAppProbe`;
docs PROTOCOL_V2/CHAT_DATA_CONTRACT/tài liệu này. Vy review tích hợp tối thiểu ở
ClientRuntime/MainFrame; Thành review dependency/contract và config deployment ID.
Local A03 và AI log được giữ nguyên, chưa commit/push, không bật E2EE mặc định.

## Kiểm chứng lõi ban đầu — 09/12/2026

> Cập nhật contract ngày 13/12/2026: mặc định TOFU thay cho bắt buộc nhập fingerprint.
> Các mô tả xác minh bắt buộc ở kết quả cũ bên dưới là hành vi lịch sử.

## Trust mặc định TOFU — 13/12/2026

- Sau LOGIN client Windows tự mở kho DPAPI v2 theo mục bên dưới; không thay kho hỏng.
  Tạo nhóm, thêm thành viên và nhận tin không bắt nhập fingerprint trước.
- Thiết bị đúng userId, cấu trúc/thuật toán hợp lệ: lần đầu ghi fingerprint vào pins
  của vault mã hóa qua atomic write rồi mới dùng. Ghi lỗi thì dừng, không gửi mutation
  hoặc ACK. Compare-and-write dùng cùng khóa vault để hai lookup đồng thời không
  thay pin của nhau. Không ghi pin/key lên server và không đổi SQL/wire protocol.
- verifiedPins phân biệt TOFU (Đã ghi nhớ lần đầu — Chưa đối chiếu) và VERIFIED
  (Đã xác minh qua kênh độc lập). Vault cũ không có verifiedPins giữ pins cũ là VERIFIED;
  trước khi thêm pin mới, sao chép riêng pins cũ sang verifiedPins. Không nâng TOFU
  thành VERIFIED chỉ vì restart hay lookup thành công.
- Tab Bảo mật có danh sách trạng thái và xác minh fingerprint tùy chọn. Xác minh sai
  hoặc khóa khác pin cũ bị từ chối, kể cả nhập fingerprint mới đúng registry hiện tại.
  V2 chưa có quy trình thay thiết bị/khôi phục; không tự reset pin hay đăng ký thay khóa.
- Khóa/deviceId đã pin thay đổi: KEY_CHANGED với thông báo rõ, chặn gửi/nhận tin mới;
  không ACK tin lỗi, không fallback plaintext. Retry ciphertext/manifest đã lưu cũng
  revalidate khóa trước mutation. Giữ nguyên outbox/candidate để điều tra/retry có kiểm soát.
- TOFU không chứng minh danh tính ở lần gặp đầu tiên, không chống server cấp khóa giả
  ngay lần đầu. Đây không phải Key Transparency; xác minh qua kênh độc lập tăng bảo đảm.

Kiểm chứng thực tế mốc TOFU:

- Java 17, `EpochTofuTest`, `EpochVaultTest`, `EpochClientCloseTest`: 9 test PASS,
  không skip; `.local/tofu-security-db-tests.log`. Gồm gửi/giải mã không xác minh,
  restart pin/verified state, legacy vault, first-use race, lỗi ghi pin, chặn fresh
  send/outbox/rotation retry khi khóa đổi và đóng vault khi worker timeout.
- `script/test-e2ee-local.ps1 -Gui -RunName tofu-default-20261213`: PASS; hai/ba
  UserApp GUI độc lập và ServerApp/JAR Java 17 + PostgreSQL 17 riêng. Tạo nhóm/chat
  trước mọi nhập fingerprint, pin TOFU chưa VERIFIED; tab Bảo mật nâng đúng pin
  qua OOB và từ chối fingerprint sai; restart/offline/U10/ADD/REMOVE/LEAVE/conflict
  và quyền giải mã sau rời qua driver. `.local/tofu-gui-gate.log` và
  `.local/e2ee-v2/tofu-default-20261213/acceptance.log`.
- `script/test-e2ee-local.ps1 -RunName tofu-core-20261213`: PASS; các client Java 17
  độc lập tự TOFU, thử thay registry trong DB riêng: fresh send và durable retry
  bị chặn, không có message mới; pin/outbox cũ giữ nguyên. Tamper/chữ ký sai,
  ciphertext, giới hạn epoch, concurrent request và mất quyền đều fail closed.
  `.local/tofu-core-gate.log`. Không thao tác thử phá dữ liệu trên Supabase.
- UserApp package lại sau chỉnh ngắt dòng mô tả Bảo mật tại
  `.local/tofu-user-final-package.log`; không đổi nghiệp vụ so với gate vừa chạy.
  Chưa nghiệm thu chuột thủ công, không chạy lại toàn bộ suite của dự án.

File mốc TOFU: `user/e2ee/EpochClient`, `LocalKeyVault`, `gui/group/E2eeKeysDialog`,
`GroupDialog`, `net/ClientRuntime`; test `EpochTofuTest`, `EpochAcceptance`,
`EpochGuiAcceptance`, `UserAppProbe`; tài liệu này, `PROTOCOL_V2`, `CHAT_DATA_CONTRACT`.
Vy review hai điểm nhỏ trong ClientRuntime (mô tả unlock và thông báo KEY_CHANGED),
Thành review cập nhật trust contract mục 14; không sửa handler/schema/DAO/server.
Giữ nguyên local A03 và AI log, không commit/push hoặc đổi cờ E2EE mặc định.

## Kết quả lịch sử trước TOFU

Căn cứ repo 02e835c0aa3dad54936360f2f0356355b076ed47 và diff chưa commit hiện tại.
Database riêng `jdbc:postgresql://127.0.0.1:55433/chatme_e2ee_test`, PostgreSQL 16.16.
Không dùng Supabase, không chạy 90_seed, không sửa config.properties của ứng dụng.

`EpochAcceptance` khởi động ServerApp từ server standalone JAR và các client từ
acceptance standalone JAR, bằng Temurin 17.0.21.1+2. Client JAR dùng code crypto,
vault, ServerConnection của UserApp; đây là client điều khiển bằng pipe, **không phải
nghiệm thu GUI UserApp**. Riêng ClientRuntime thật cũng đã LOGIN/unlock/sync/send.
Đây là mốc lõi trước đó; kết quả GUI hoàn thiện nằm ở phần ngày 10/12 bên dưới.

Các gate đã chạy PASS trong `.local/e2ee-v2/gate-final-03/acceptance.log`:

1. Tạo nhóm mới, đối chiếu fingerprint qua kênh controller trực tiếp giữa các worker
   (mô phỏng OOB), trao wrapped keys và gửi/giải mã ciphertext qua TLS/DB thật.
2. Đóng hẳn cả hai process rồi mở lại; đọc lịch sử, gửi tiếp và gửi lại ciphertext
   đã nằm trong outbox trước restart. Không dùng đối tượng crypto RAM của process cũ.
3. Thêm C, xoay khóa; C không đọc epoch trước khi gia nhập. Xóa C, xoay khóa; C bị
   từ chối API và vẫn không giải mã được tin mới khi bỏ qua API và thử mọi khóa AES
   đã giữ. Restart A/B sau rotation vẫn đọc được epoch mới.
4. B offline; receipt còn NULL. LOGIN + unlock tự sync nền không mở chat; ACK sau
   lưu kho. Thử chữ ký/ciphertext sửa, fingerprint sai, registry kiểm thử thay khóa,
   request trùng đồng thời cho rotation/send và lỗi lưu vault. Không fallback.

Kiểm thử hồi quy/khóa: EpochVaultTest, ServerConnectionTest, ChatDeliveryControllerTest,
18 tests, 0 failure/error, chạy Surefire bằng Java 17. Kho hỏng/sai password/sai tài
khoản không bị ghi đè, missing vault không tự provision, process thứ hai bị khóa.

## Chạy lại

Chỉ chuẩn bị schema 01/02/03/05/06/07/08/09 một lần trên database **trống, riêng** nêu
trên; không dùng 00/90, không dùng script/local-postgres.ps1 vì script đó có seed.
Khởi động PostgreSQL portable cục bộ trên cổng 55433, rồi:

```powershell
& script/test-e2ee-local.ps1
& script/test-e2ee-local.ps1 -Gui
```

Script cố định URL loopback/database thử nghiệm, tạo fixture có username ngẫu nhiên,
không truncate/reset database; giữ bằng chứng từng lần trong `.local/e2ee-v2/run-*`.
Không xuất password kho/khóa riêng/khóa nhóm. Thông tin đăng nhập fixture và password
kho chỉ truyền qua environment trong cây process. Kho thử AES-GCM và TLS PKCS12 ở
thư mục lần chạy; password kho không được lưu cùng kho. Đây không phải chức năng backup.

## API dùng trong ứng dụng

Sau LOGIN, UI cần thu password/path trên EDT rồi gọi trên worker:

```java
ClientRuntime.unlockGroupKeys(path, password, false); // false: không tự tạo khi thiếu
var keys = ClientRuntime.groupKeys();
keys.verifyDevice(otherUserId, fingerprintComparedOutOfBand);
var created = keys.create("Tên nhóm", List.of(otherUserId));
String groupId = created.getAsJsonObject("manifest").get("groupId").getAsString();
keys.send(groupId, "Nội dung");
keys.rotate(groupId, "ADD", thirdUserId);   // tất cả khóa cần dùng đã được pin
keys.rotate(groupId, "REMOVE", thirdUserId);
```

Provision kho đầu tiên phải là lựa chọn tường minh (`provision=true`). Không lấy
fingerprint từ GET rồi tự xác nhận nó là đáng tin. `pendingOperations/retryPending`
cho phép gửi lại đúng operation/cipher đã lưu, không sinh khóa/nonce thay khi timeout.
Xung đột epoch/candidate hoặc registry đổi khóa dừng thao tác; không tự ghi đè pin.
Không có phục hồi khóa ở máy mới hoặc khi mất kho/password.

ClientRuntime unlock đăng ký listener trước khi tự sync pending, phát event giải mã
trên EDT. Controller plaintext bỏ qua E2EE1 để không ACK hộ. RemoteChatData gửi/đọc
qua EpochClient khi metadata có cryptoGroupId; thiếu kho/khóa báo lỗi, không fallback.
Recall/delete/clear invalidates durable inbox. Preview server chỉ là placeholder.
ChatPanel chặn đưa draft/nội dung nhóm mã hóa sang LLM hoặc form bằng chứng spam.

## Hoàn thiện GUI — 10/12/2026

Đã chạy hai UserApp thật (thêm cửa sổ thứ ba khi kiểm tra membership), mỗi app một
JVM Temurin Java 17 và một kho riêng. Test-only UserAppProbe gọi UserApp.main trong
JAR standalone, thao tác component Swing trên EDT; không gọi BUS để thay cho nút
tạo/gửi/tìm/duyệt rời. Fixture API chỉ dùng để tạo hai candidate xung đột, sau đó
khôi phục bằng GUI. Không có seed/fallback mock. Bằng chứng:

- `.local/e2ee-v2/gui-release-check/acceptance.log`: toàn bộ GUI PASS; ảnh `01-keys-*`,
  `02-online-*`, `03-local-search-jump`, `04-conflict-resolved`, `04-after-leave-B`.
- `.local/e2ee-v2/core-final/acceptance.log`: hồi quy lõi, malformed LEAVE,
  concurrent requests và adapter A03 phân biệt legacy qua AdminRuntime/server thật.
- `.local/e2ee-gui-regression.log`: 18 test, 0 failure/error, chạy bằng JVM Java 17
  (`EpochVaultTest`, `ServerConnectionTest`, `ChatDeliveryControllerTest`).
- Native computer-use helper bị lỗi khởi tạo `failed to write kernel assets`;
  không có kiểm tra chuột bằng helper đó. Bằng chứng GUI dùng cửa sổ đang hiển thị,
  snapshot component/DB assertion và ảnh printAll của Swing; không gọi client CLI là GUI.

Các ca đã chạy:

1. MainFrame sau LOGIN mở màn kho, provision tường minh hoặc unlock kho cũ. Mật khẩu
   được xóa khỏi form sau thành công. Hiển thị fingerprint riêng; nhập fingerprint
   qua kênh độc lập để pin người khác, khóa sai bị chặn. Không tự pin GET.
2. GroupDialog tạo GROUP_EPOCH_V1; A gửi, B hiển thị và ACK read. Đóng hẳn cả hai
   process, mở lại kho cũ và tiếp tục đọc/gửi, fingerprint thiết bị không đổi.
3. B offline → A gửi → B LOGIN/unlock tự nhận và ACK delivered trước khi chọn chat.
4. U10 tìm nội dung tại máy, tìm mọi nhóm E2EE đã giải mã, phân trang 20+3 kết quả;
   bấm tin cũ ngoài trang mới nhất tải lại ciphertext và highlight đúng messageId.
   Keyword E2EE không gửi lên server. Sender/date/keyword kết hợp AND, ngày theo HCM.
5. Thêm C qua màn nhóm tạo epoch mới; C chỉ đọc được epoch đã cấp. Xóa C qua menu
   thành viên tạo epoch mới và đóng nhóm ở màn C. Không cấp khóa cũ hồi tố.
6. Hai Admin chuẩn bị candidate khác nhau. Candidate thua chặn gửi. Người dùng
   chọn nhóm/UUID, xác nhận đối chiếu trên màn khóa; kiểm signature/pin/previousHash,
   unwrap rồi archive candidate/outbox thua trong kho mã hóa và tiếp tục gửi.
   Không ghi đè epoch đã commit, không đổi pin và không tự gửi lại draft cũ.
7. LEAVE hai bước: người xin rời chọn successor nếu là Admin cuối; GUI thông báo
   vẫn là thành viên trong khi chờ. Thiết bị còn lại duyệt/sinh khóa, server đổi
   role + membership + epoch + group_events + request trong cùng transaction.
   Leaver không sinh/nhận khóa mới. Nhóm còn một người hợp lệ; không rời về 0.
8. Sau khi đóng cửa sổ A/C, runner mở kho thử trong RAM và thử mọi khóa cũ/candidate
   archive để giải mã ciphertext cuối. Tất cả đều AEADBadTagException, độc lập với
   việc server đã từ chối quyền xem. Không xuất khóa ra log/file plaintext.

Đã sửa deadlock users/conversation/receipt FK phát hiện khi GUI đồng thời tải khóa,
gửi và ACK: khóa toàn bộ current users theo ID trước group/conversation, revalidate
membership khi lấy khóa xong. Không che bằng auto-retry mutation. History reload
yêu cầu đúng số item còn thiếu để không phình cửa sổ hay bỏ qua cursor khi frame nhỏ.

### Bật ở môi trường đã duyệt

Mặc định vẫn tắt cả hai phía. Chỉ sau backup/review/schema phù hợp:

```text
ServerApp: -Dchat.e2ee.enabled=true
UserApp config: e2ee.gui.enabled=true
```

Mở Cài đặt → Bảo mật → Nâng cao để xác minh tùy chọn. Không dùng nhóm legacy để thử bật mã hóa; tạo nhóm mới và mở kho;
khóa lần đầu được ghi nhớ qua TOFU theo mục cập nhật trên. API plaintext không
được làm fallback khi metadata/khóa thiếu hoặc phiên/người dùng thay đổi.

Không hỗ trợ nhiều thiết bị/tự recovery, MLS, forward secrecy/PCS, tìm ciphertext
trên server hoặc tự tiết lộ plaintext cho LLM/spam. Tìm local chỉ phủ phần đã giải mã;
GUI ghi rõ phạm vi này. Pending LEAVE không thay membership cho tới khi được duyệt;
request stale phải gửi lại theo epoch mới, không tự chọn successor hoặc tự đổi khóa.

## Áp dụng database đã có và review

`08_group_epoch_v1.sql` tạo 4 bảng; `09_e2ee_leave_requests.sql` thêm request rời nhóm.
Cả hai đều additive, không relabel hoặc sửa messages/conversations cũ.
Database đã có chỉ cần các script 08/09 còn thiếu sau backup/review, **không
chạy lại 01–90**. Lượt này chưa áp dụng trên database dùng chung. Không DROP các bảng
crypto để rollback khi đã có dữ liệu; tắt feature gate và giữ backup/metadata/khóa.

Thành review: command/DTO mới ở PROTOCOL_V2, shared EpochCrypto, script 08/09 và 3 dòng
đăng ký opt-in trong Phase1Application. Vy review: vòng đời vault/unlock/sync/close
trong ClientRuntime và một điểm mở dialog ở MainFrame. Không sửa auth/social,
SessionManager, heartbeat, spam/LLM handler. A03 giữ nguyên DB flag legacy nhưng
adapter không dùng cờ đó làm bằng chứng E2EE; cryptoMode quyết định nhãn V2.

## File của mốc này

- `docs/PROTOCOL_V2.md`, `docs/CHAT_DATA_CONTRACT.md`, tài liệu này.
- `common/src/main/java/vn/chat/common/crypto/EpochCrypto.java`.
- `script/08_group_epoch_v1.sql`, `script/test-e2ee-local.ps1`.
- `script/09_e2ee_leave_requests.sql`.
- `server/src/main/java/vn/chat/server/app/Phase1Application.java`.
- `server/src/main/java/vn/chat/server/handler/group/EpochGroupService.java`,
  `GroupService.java`; `handler/chat/ChatReadService.java`.
- `user/src/main/java/vn/chat/user/e2ee/LocalKeyVault.java`, `EpochClient.java`.
- `user/src/main/java/vn/chat/user/net/ClientRuntime.java`, `RemoteChatData.java`,
  `ChatDeliveryController.java`; `user/gui/chat/ChatPanel.java` (chặn LLM/spam).
- `server/src/test/java/vn/chat/server/phase2/EpochAcceptance.java`, `EpochVaultTest.java`.
- GUI: `user/gui/group/E2eeKeysDialog.java`, `GroupDialog.java`,
  `user/gui/chat/MessageSearchDeletePanel.java`, `user/navigation/MainFrame.java`.
- Legacy metadata: `server/dao/group/AdminGroupRepository.java`, `admin/dao/AdminGroupDAO.java`.
- Test-only GUI driver: `server/src/test/java/vn/chat/server/phase1/UserAppProbe.java`,
  `server/src/test/java/vn/chat/server/phase2/EpochGuiAcceptance.java`.

Thay đổi có sẵn ở `ai-log/AI_USAGE_LOG.md` không thuộc mốc này và không bị chỉnh sửa.

## Xử lý blocker sau review — 10/12/2026

Xem [E2EE_RELEASE_REVIEW.md](E2EE_RELEASE_REVIEW.md#xử-lý-điểm-chặn--10122026)
cho phân loại/sửa lỗi metadata, assertion A03 theo contract, cleanup vault timeout,
race stale search và phân biệt ảnh native với artifact printAll/BLIT.
Lượt cuối clean verify chạy Java 17 thật trên PostgreSQL 17.12 riêng: **270/270 PASS**
(268 ca gốc và 2 regression close), không skip. Gate lõi JAR gồm biên 100000 tin/epoch
PASS; khi đầy epoch V2 chặn an toàn, không có action rotation giữ nguyên roster mới.

SQL08/09 mới harden ACL/RLS ngay trong transaction tạo bảng; SQL10 dành cho các bảng
đã có từ bản cũ. Đã diễn tập backup/restore PG17 và quyền owner NOSUPERUSER trên local;
chưa áp dụng lên Supabase. Không tự bật cờ mặc định. Tất cả kết quả GUI, bằng chứng
và điều kiện vận hành cần Thành/Vy review nằm trong tài liệu review nêu trên.

### Retry từ form nhóm sau timeout (U11-10/U11-11)

`EpochClient.create` đối chiếu CREATE chưa xác nhận theo tên và roster trong outbox bền vững trước khi sinh UUID mới. Bấm lại cùng thông tin gửi lại đúng payload đã ký; đổi thông tin khi CREATE còn pending bị chặn để người dùng xử lý tác vụ cũ. `rotate` đối chiếu group/action/target trong outbox trước khi tải epoch và tạo candidate mới; hành động khác trên cùng nhóm bị chặn cho đến khi tác vụ cũ được xác nhận. `prepareRotation` cũng chặn khi nhóm còn manifest pending và kiểm tra target còn/chưa là thành viên trước khi sinh khóa. Không tự retry sau timeout, không xóa candidate chưa xác nhận hoặc thay khóa tin cậy để lấy thành công. Các form hiện có gọi qua API này nên lần bấm lại tiếp tục tác vụ cũ, kể cả sau khi mở lại kho.
