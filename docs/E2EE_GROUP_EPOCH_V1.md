# GROUP_EPOCH_V1 — TV2, 09/12/2026

Đây là E2EE giới hạn bằng primitive JCA/JCE Java 17, không phải MLS. BC MLS/mls-rs
không được thêm vào POM hoặc ứng dụng. Không có forward secrecy/PCS; thành viên có
khóa có thể sao chép nội dung. Threat model không bao gồm malware/admin trên máy,
swap/crash dump hoặc rollback toàn bộ backup hợp lệ của kho.

## Kiểm chứng lõi ban đầu — 09/12/2026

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

Mở lại màn khóa từ menu Trò chuyện → Khóa nhóm E2EE. Không dùng nhóm legacy để
thử bật mã hóa; tạo nhóm mới và xác minh từng thiết bị trước. API plaintext không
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
