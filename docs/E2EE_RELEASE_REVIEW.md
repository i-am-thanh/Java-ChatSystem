# TV2 — rà soát và chuẩn bị rollout GROUP_EPOCH_V1, 10/12/2026

Căn cứ HEAD `02e835c0aa3dad54936360f2f0356355b076ed47` và toàn bộ diff E2EE chưa
commit. Đây là kế hoạch để Thành/Vy review, không phải phê duyệt migration/bật tính năng.
Không sửa AI log, config dùng chung, dữ liệu Supabase; không commit/push.

## Phạm vi và phát hiện của lượt rà soát trước

Các điểm dưới đây là trạng thái trước lượt sửa blocker. Xem mục “Xử lý điểm chặn”
ở cuối tài liệu để biết cách sửa và kết quả kiểm chứng mới; không coi các FAIL lịch sử
là kết quả của bản đã sửa.

Đã rà phần tracked và untracked: encoding/primitive, vault, EpochClient, server
transaction/quyền/rotation/receipt, adapter chat/nhóm/A03, GUI/search, SQL và driver.
Không thêm MLS/dependency BC. Không thấy đường chủ động fallback plaintext trong
adapter E2EE; legacy được phân biệt bằng cryptoMode. Đây là review ứng dụng, không
thay thế kiểm toán mật mã độc lập.

Các điểm chưa thể coi là sẵn sàng dùng chung:

1. **Hồi quy test:** `PostgresChatGuiDataTest.catchUpAcrossMultipleFramesDoesNotLoseMessagesInABurst`
   gọi `RemoteChatData.send` trước khi tải metadata nên gặp IllegalStateException.
   Phải thống nhất API: chuẩn bị metadata trong fixture/caller hoặc fetch metadata
   có kiểm quyền ngay trong adapter trên worker. Không bỏ guard để gửi plaintext
   khi chưa biết cryptoMode. `TwoUserAppChatTest` cũng dừng ở fixture burst tạo
   ChatBUS mới chưa có metadata (online/offline GUI trước đó đã PASS).
   A03 `systemAdminOnlyCurrentMembershipCountsAndMetadataOnly` kỳ vọng keySet cũ,
   không chấp nhận field cryptoMode được thêm có chủ đích. Cần cập nhật assertion
   contract và giữ kiểm tra không lộ nội dung chat. Review này không sửa nghiệp vụ
   ứng dụng hoặc sửa ba ca hồi quy FAIL đó.
2. **Đóng kho:** `EpochClient.close()` ném lỗi khi awaitTermination quá 5 giây trước
   `vault.close()`. RPC có thể còn đang chờ phản hồi; cần cleanup bằng finally và
   kiểm thử timeout/logout/reopen kho. Đây là phát hiện từ code, chưa có test tái hiện
   nhánh timeout này. Không làm mất khóa bằng cách tự tái tạo vault.
3. **Quyền DB:** 08/09 chưa harden quyền/RLS. Default ACL live cho creator postgres
   vẫn có quyền TRUNCATE/REFERENCES/TRIGGER cho anon/authenticated/service_role.
   RLS không thay thế REVOKE các quyền đó. Chưa được áp dụng nguyên xi rồi bật rộng.
4. **Vận hành:** hết 100000 tin/epoch bị chặn; API hiện chỉ rotation cùng ADD/REMOVE/LEAVE,
   chưa có thao tác đổi khóa giữ nguyên roster. Giữ giới hạn, ghi rõ cách ngừng gửi
   và xử lý có review; không hứa nhóm dùng vô thời hạn hoặc tự tăng giới hạn.
5. Cần kiểm tra chuột/bàn phím/DPI thực tế. Driver thao tác Swing component trên EDT
   không kiểm chứng focus, hit-target, native file interaction hay toàn bộ usability.

## Kiểm tra tương thích Supabase — chỉ đọc

Đã kết nối JDBC bằng TLS verify-full từ config hiện có. Transaction read-only được
xác nhận `transaction_read_only=on`, cuối cùng rollback; chỉ đọc pg_catalog và
information_schema, không đọc/xuất hàng dữ liệu người dùng.

- Live PostgreSQL **17.12**, current_schema public, search_path `$user, public, extensions`.
- `public.users.id`, `public.conversations.id`, `public.messages.id`: bigint NOT NULL,
  mỗi bảng có PRIMARY KEY(id). messages.content là text; timestamp là timestamptz.
- Chưa có relation public có tên `e2ee_%` tại thời điểm audit.
- Role kết nối postgres không superuser, có BYPASSRLS, có CREATE/USAGE public.
- Default ACL phụ thuộc **creator**: postgres khác supabase_admin; creator khác có
  thể cấp cả SELECT/INSERT/UPDATE/DELETE cho API roles. Không suy ACL từ tên project.

Bằng chứng cục bộ: `.local/e2ee-supabase-schema-audit.txt`; helper
`.local/E2eeSchemaAudit.java` dùng lại parser config an toàn, không in credentials.
`.local/e2ee-supabase-structural-copy.sql` chỉ chứa cột/type/nullability/PK/UNIQUE của
ba bảng tham chiếu. Đây **không phải full clone**: không có row data, defaults,
unrelated FK, trigger, RLS/policy, extension hoặc ACL của Supabase.

Trên PostgreSQL local 16.16, database mới `chatme_e2ee_schema_review_20261210`:

- Dựng bản sao cấu trúc trên; chạy 08 → 09 → 08 → 09: PASS.
- Kiểm kê đủ 5 bảng và FK/PK/UNIQUE/CHECK: PASS.
- Chạy nội dung 08/09 trong một transaction/schema tạm rồi ROLLBACK: không còn schema:
  PASS (`.local/e2ee-migration-rollback-check.log`).

Kết luận: tương thích kiểu/FK và cú pháp trên bản sao đã kiểm. **Chưa chứng minh**
deployment ACL/RLS/lock trên Supabase 17, full restore, hoặc hiệu năng dữ liệu thật.
IF NOT EXISTS không kiểm tra bảng có sẵn đúng cấu trúc: trước deploy phải audit lại,
nếu có bảng cùng tên khác định nghĩa thì dừng, không DROP/ghi đè để chạy tiếp.

## Thứ tự backup, migration và rollout đề xuất

1. Thành/Vy review contract/điểm nối, các lỗi bên trên, bản build, danh sách file.
   Chốt người vận hành, cửa sổ bảo trì, creator/role DB và khả năng restore/PITR.
   Giữ `chat.e2ee.enabled` và `e2ee.gui.enabled` tắt; không migration tự động khi start.
2. Sao lưu trước thay đổi bằng công cụ PostgreSQL tương thích server **17** hoặc
   backup Supabase đã được xác nhận khả dụng. Bản logical backup cần schema + data
   + sequence + quyền/policy cần thiết; quản lý role/global riêng theo quyền dịch vụ.
   Không dùng pg_dump 16 hiện có để dump server 17. Không chạy công cụ Import của
   repo vào Supabase đang có dữ liệu: công cụ đó phục vụ đích trống, không incremental.
   Mã hóa backup, hạn chế ACL, ghi checksum/thời điểm, thử restore vào DB riêng rồi
   đối chiếu số dòng/sequence/constraints/quyền trước khi cho phép tiếp tục.
3. Backup vault từng tài khoản khi app đã đóng, lưu mật khẩu ở kênh riêng. Backup DB
   không có private/group keys và không thể tự khôi phục chúng. Chưa có quy trình
   tiếp tục gửi an toàn từ vault backup cũ; V2 chỉ nghiệm thu restart kho hiện hành.
4. Audit lại live catalog read-only: đúng PK bigint/FK, tên bảng trống hoặc định nghĩa
   khớp, không DDL đồng thời; kiểm search_path, creator, ACL, policy và Data API exposure.
   Dùng bản clone PostgreSQL 17 với cấu hình quyền tương ứng để diễn tập toàn migration.
5. Migration qua kết nối TLS verify-full, `psql -X -v ON_ERROR_STOP=1`, credential qua
   kho bí mật/pgpass có ACL, không ghi password vào command/log. Ép search_path public,
   đặt lock_timeout/statement_timeout phù hợp cửa sổ; hết timeout dừng để xem lock.
   Chạy **08 trước 09**, không chạy 00–07/90 hoặc seed. Hai script tự BEGIN/COMMIT;
   không chỉ bọc ngoài bằng BEGIN rồi hy vọng COMMIT nội bộ không có tác dụng.
6. Bản hardening đã được chuẩn bị trong 08/09 và `10_e2ee_acl_rls.sql` để Thành review,
   **chưa áp dụng Supabase**. 08/09 harden **trong cùng transaction
   tạo bảng trước COMMIT**: REVOKE ALL từ PUBLIC/anon/authenticated và API role không
   được dùng, ENABLE RLS không thêm policy cho API roles; grant tối thiểu cho server
   DB role đã chốt. Kiểm tra default privileges đúng creator cho các lần sau.
   Chỉ RLS không chặn TRUNCATE; role BYPASSRLS của server vẫn phải kiểm session/quyền.
   Không để khoảng thời gian bảng mới commit với quyền API chưa được thu hồi.
   10 dùng cho DB đã có 08/09 thiếu hardening. Không chỉnh default privileges của
   schema public cho mọi bảng tương lai vì đó là phạm vi chung của các thành viên khác.
   Các migration mới của TV2 tự revoke đúng bảng trước commit. SQL đã diễn tập local;
   vẫn chưa thực thi hardening trên Supabase.
7. Sau DDL: kiểm constraints/ACL/RLS bằng catalog, xác nhận anon/authenticated không
   SELECT/INSERT/UPDATE/DELETE/TRUNCATE/REFERENCES/TRIGGER các bảng mới; baseline legacy
   rows/flags không đổi. Nếu bước này lỗi, giữ gate tắt và xử lý trước rollout.
8. Deploy cùng version server/UserApp/AdminApp đã kiểm. Chỉ opt-in tài khoản pilot
   sau khi được duyệt; provision kho, so fingerprint qua kênh độc lập, tạo nhóm mới.
   Chạy hai GUI + restart/offline/ADD/REMOVE/LEAVE/ACK/fail-closed trên môi trường đã duyệt.
   Không chuyển LEGACY_PLAINTEXT thành E2EE bằng sửa cờ. Chưa bật mặc định toàn nhóm.

## Rollback và bảo toàn dữ liệu

- Mỗi script lỗi trước COMMIT: PostgreSQL rollback transaction của script đó. Nếu 08
  thành công và 09 lỗi, giữ 08, gate tắt, sửa nguyên nhân và chạy lại 09; không reset DB.
- Trước khi có encrypted writes: ưu tiên để bảng additive rỗng, giữ gate tắt; muốn gỡ
  DDL phải có phê duyệt, chứng minh 5 bảng đều rỗng và không dependency mới. Thứ tự
  dependency: leave_requests → messages → epochs → groups → devices; không CASCADE
  vào bảng ứng dụng. Không cung cấp lệnh DROP tự chạy trong đợt review này.
- Sau khi đã có nhóm/tin E2EE: **không DROP/DELETE** metadata/manifest/capsule/ciphertext
  và không hạ client sang plaintext. Dừng mutation E2EE, giữ JAR hỗ trợ đọc cùng vault,
  backup mới và forward-fix. Disable API đồng nghĩa E2EE read/sync có thể tạm ngừng;
  không hứa disable flag vẫn đọc được nếu API GET bị tắt.
- Restore DB toàn bộ/PITR có thể mất cả cập nhật auth/social/admin không thuộc TV2;
  phải phối hợp cả nhóm và xác định điểm phục hồi. Không coi backup DB + vault cũ là
  khôi phục gửi an toàn: có nguy cơ state/epoch/receipt lệch, cần revalidation riêng.

## Ownership và phạm vi commit

Thành review: common/crypto/EpochCrypto, docs/PROTOCOL_V2, SQL08/09, đăng ký opt-in
trong Phase1Application, quyền DB và DTO metadata A03. Vy review: ClientRuntime,
MainFrame (unlock/sync/logout/lifetime), tương thích listener/login. Không sửa
SessionManager/auth/social/heartbeat hoặc spam handler. ChatPanel chỉ chặn tiết lộ
nội dung E2EE tới LLM/spam, cần Thành xác nhận UX tương thích phần TV3.

Commit E2EE gồm toàn bộ file của mục “File của mốc này” trong E2EE_GROUP_EPOCH_V1.md,
và tài liệu review này. **Loại ai-log/AI_USAGE_LOG.md** (thay đổi có sẵn của Trang),
mọi `.local`, target/JAR, fixture credentials, vault và ảnh/log thử nghiệm.

## Kết quả chạy kiểm tra lượt review

Windows giữ `server/target/server-1.0.0-standalone.jar`: hai lần clean dừng ở xóa
artifact, chưa tới test server. Không kill process người dùng hoặc sửa ACL để ép xóa.
Đã copy nguồn/POM/wrapper/script/docs vào `.local/e2ee-full-review-copy`, không copy
config dùng chung/target/Git. SHA256 của cả 27 file E2EE trước review khớp bản gốc;
tài liệu review mới này là file thứ 28. Build/test từ bản sao không sửa code để chạy.

Lệnh (trong bản sao, env CHAT_TEST_DB_URL/USER/PASSWORD trỏ cluster local riêng):

```powershell
.\mvnw.cmd -o -B clean verify '-Dmaven.compiler.release=17' '-Djvm=<Java17>/bin/java.exe'
# Test gate cố định 55433 chạy thêm, không bị tính là đã pass khi bị skipped:
.\mvnw.cmd -o -B verify '-Dtest=PostgresAdminGroupTest,PostgresMessageSearchTest,PostgresU10MutationTest' '-Dsurefire.failIfNoSpecifiedTests=false' '-Dmaven.compiler.release=17' '-Djvm=<Java17>/bin/java.exe'
.\mvnw.cmd -o -B package -DskipTests '-Dmaven.compiler.release=17'
```

- Reactor package: **PASS** toàn bộ common/user/admin/server; skipTests chỉ dùng
  đóng gói, không có nghĩa test xanh. Log `.local/e2ee-full-package-copy.log`.
- Clean verify: **FAIL**. User 64/64 PASS, admin 40/40 PASS. Server 164 test:
  147 PASS, 1 failure, 1 error, 15 skipped do gate cổng. Log `.local/e2ee-full-verify-copy.log`.
- Chạy thêm 15 ca tại 55433: 14 PASS, 1 failure A03 nêu trên, 0 skip.
  Log `.local/e2ee-port55433-tests.log`. Tổng **268 test duy nhất đã thực chạy:
  265 PASS, 2 failure + 1 error**, không có test còn bỏ qua sau lượt bổ sung.
  EpochVaultTest 2/2, SupabaseTransferTest 6/6 PASS. Transfer chỉ đụng database
  transfer thử trên cluster local 55432 do lượt này tạo, không import vào Supabase.
- Compiler hiện có JDK 25 với `--release 17`; Surefire dùng Temurin **17.0.21.1**
  thực sự (XML java.specification.version=17), không chỉ source/target 17.
- GUI E2EE driver chạy lại từ các JAR vừa build bằng Java 17: **PASS** toàn bộ
  `.local/e2ee-v2/review-20261210-gui-final/acceptance.log`. Hai/ba process UserApp,
  ServerApp TLS/PostgreSQL 16.16 riêng; provision/pin sai/đúng, tạo/gửi/read, restart,
  offline, local search/jump, 20+3 paging, ADD/REMOVE, candidate race/reconcile,
  LEAVE/admin transfer, thử mọi khóa retained/archived của người bị loại đều thất bại
  với AEADBadTagException. Ảnh 01/02/03/04 nằm cùng thư mục.
- Review ảnh phát hiện assertion jump cũ chỉ đợi highlightedMessage, có thể chụp
  trước khi row render. Lượt review chỉ sửa hai file test `UserAppProbe.java` và
  `EpochGuiAcceptance.java` để đợi đúng row focusedMessage_ID tồn tại, isShowing,
  getVisibleRect không rỗng và nội dung đúng. Không sửa application để ép gate PASS.
  Kết quả gate siết này ghi riêng ở review-20261210-gui-visible.
  Gate siết **PASS** toàn bộ; tuy nhiên ảnh printAll `03-local-search-jump.png`
  vẫn có vùng chat trống dù assertion component/isShowing/visibleRect đã đạt.
  Do đó chỉ xác nhận model/component ID và viewport theo driver; chưa xác nhận
  pixel/highlight thực sự trên màn hình native. Cần kiểm tra trực quan chuột trước
  khi đóng nghiệm thu nhảy/scroll GUI; không dùng dòng PASS của runner làm bằng
  chứng cho phần hình ảnh này. Ảnh online-B hiển thị nội dung tin bình thường.
- GUI plaintext regression `TwoUserAppChatTest`: online và offline/READ **PASS**
  trước khi FAIL ở burst fixture; lịch sử/nhóm/vòng đời listener sau điểm đó chưa chạy
  trọn trong ca này. Không gom ca này vào kết quả GUI E2EE PASS.
- Gate lõi chạy lại **PASS** `.local/e2ee-v2/review-20261210-core/acceptance.log`:
  ciphertext/khóa qua restart, exact outbox, offline/ACK sau save, sai fingerprint,
  sửa ciphertext/chữ ký, registry thay khóa, lỗi lưu vault, request trùng đồng thời,
  hai manifest Admin tranh epoch và A03 legacy adapter qua AdminRuntime thật.
- **Chuột thủ công/native helper: CHƯA KIỂM TRA**. Driver dùng doClick/setText và
  component snapshots trên EDT; ảnh là Swing printAll, không chứng minh native
  hit-test/focus/tab-order/DPI. Lượt trước native helper lỗi khởi tạo kernel assets.
- `git diff --check`: PASS. SHA256 AI log giữ nguyên
  `13CC53B5948BB47701CEA5355FAA9DA666EA502254CA97592E05E2B908E2E41D`.

Các log gui-release-check/core-final là bằng chứng lượt trước; các đường
review-20261210 ở trên mới là lượt chạy review này. Chưa bật mặc định hoặc deploy chung.

## Danh sách 28 file đề nghị commit sau khi sửa/chốt các điểm review

```text
admin/src/main/java/vn/chat/admin/dao/AdminGroupDAO.java
common/src/main/java/vn/chat/common/crypto/EpochCrypto.java
docs/CHAT_DATA_CONTRACT.md
docs/E2EE_GROUP_EPOCH_V1.md
docs/E2EE_RELEASE_REVIEW.md
docs/PROTOCOL_V2.md
script/08_group_epoch_v1.sql
script/09_e2ee_leave_requests.sql
script/test-e2ee-local.ps1
server/src/main/java/vn/chat/server/app/Phase1Application.java
server/src/main/java/vn/chat/server/dao/group/AdminGroupRepository.java
server/src/main/java/vn/chat/server/handler/chat/ChatReadService.java
server/src/main/java/vn/chat/server/handler/group/EpochGroupService.java
server/src/main/java/vn/chat/server/handler/group/GroupService.java
server/src/test/java/vn/chat/server/phase1/UserAppProbe.java
server/src/test/java/vn/chat/server/phase2/EpochAcceptance.java
server/src/test/java/vn/chat/server/phase2/EpochGuiAcceptance.java
server/src/test/java/vn/chat/server/phase2/EpochVaultTest.java
user/src/main/java/vn/chat/user/e2ee/EpochClient.java
user/src/main/java/vn/chat/user/e2ee/LocalKeyVault.java
user/src/main/java/vn/chat/user/gui/chat/ChatPanel.java
user/src/main/java/vn/chat/user/gui/chat/MessageSearchDeletePanel.java
user/src/main/java/vn/chat/user/gui/group/E2eeKeysDialog.java
user/src/main/java/vn/chat/user/gui/group/GroupDialog.java
user/src/main/java/vn/chat/user/navigation/MainFrame.java
user/src/main/java/vn/chat/user/net/ChatDeliveryController.java
user/src/main/java/vn/chat/user/net/ClientRuntime.java
user/src/main/java/vn/chat/user/net/RemoteChatData.java
```

## Xử lý điểm chặn — 10/12/2026

### Phân loại ba ca hồi quy

- `PostgresChatGuiDataTest` và fixture burst trong `TwoUserAppChatTest` bộc lộ lỗi
  ứng dụng: `RemoteChatData.open()` và một ChatBUS mới không hứa đã có snapshot
  hội thoại, nhưng send trước đây chỉ chấp nhận cache có sẵn. Sửa adapter tải
  CONVERSATION_LIST đã xác thực khi thiếu metadata, rồi chọn E2EE/plaintext theo
  cryptoMode. Không bỏ guard: lookup lỗi/mất quyền/thiếu định danh E2EE vẫn dừng;
  không gọi MESSAGE_SEND để thử vận may. Hai test giữ nguyên assertion/fixture.
- A03 là assertion cũ: contract mục 14.5 đã yêu cầu cryptoMode. Assertion vẫn so
  keySet chính xác, bổ sung đúng field và xác nhận PLAINTEXT; thêm kiểm tra legacy
  encrypted=true phải trả LEGACY_PLAINTEXT, metadata keySet không thêm nội dung chat.
  Không chỉ đổi thành containsAll hoặc bỏ kiểm tra field lạ.
- Khi chạy trên PG17 còn phát hiện race của U10 stale hit: refresh nền phát hiện
  context NOT_FOUND trước callback nhảy, làm callback bị loại vì version đã đổi
  mà thông báo không còn tin chưa được hiện. ChatPanel gọi refreshUnavailable()
  để cùng làm mới kết quả và báo lý do. Assertion cũ của PostgresMessageSearchTest
  được giữ nguyên; chạy lại 15 ca A03/U10 đã PASS.

### Cleanup kho và giới hạn epoch

EpochClient.close đánh dấu closed, unsubscribe, shutdown/await worker rồi **luôn**
đóng vault trong finally. Lỗi unsubscribe/timeout/interruption vẫn được báo, lỗi
cleanup được suppressed; giữ cờ interrupt. Close lặp an toàn. Worker trả về muộn
không thể dùng vault đã đóng hoặc khởi tạo callback/ACK mới qua luồng nhận đó.
Request đã truyền trước close có thể vẫn commit ở server; close không hứa hủy mutation
hoặc ACK đã bay trên mạng. Inbox/outbox đã durable trước request nên retry/restart an toàn.
Hai test EpochClientCloseTest giữ một exchange không chịu interrupt, kiểm timeout
5 giây và close bị interrupt: vault cũ unusable, file lock được thả, kho mở lại
đúng thiết bị ngay khi worker cũ còn bị chặn. Không đọc private field bằng reflection.

V2 chọn **chặn an toàn tại 100000 tin/epoch**, không thêm action rotate giữ nguyên
roster. Counter client bền vững chặn trước outbox; server đếm trong transaction
và trả EPOCH_CONFLICT trước insert. Không reset counter bằng đối chiếu candidate,
không auto re-encrypt/retry ở epoch mới, không tự thay membership và không fallback
plaintext. Draft/outbox giữ nguyên để người dùng xử lý. Tạo nhóm mới hoặc thay đổi
membership hợp lệ có rotation là quyết định tường minh của người dùng/Admin.
EpochAcceptance có gate biên: nâng counter kho thử rồi khôi phục; padding đúng
100000 hàng trong DB acceptance riêng, kiểm server từ chối và không commit tin
mới, cuối cùng xóa toàn bộ padding trong finally. Filler không có receipt để không
được sync như tin thật. Đây là fixture đếm, không giả gọi 100000 cipher là đã xác minh.

### Hiển thị tin cũ và nguyên nhân printAll trống

Driver cũ chỉ kiểm model/highlightedMessage; driver đã siết row ID/isShowing/visibleRect
và lưu hình học viewport. Đo được row y=129, viewport y=129, nên tin nằm ở y=0 của
viewport, đúng logic nhảy. So sánh cùng cửa sổ UserApp:

- Ảnh màn hình thật qua Robot của test driver (chỉ vùng JFrame UserApp đang active)
  hiện nội dung tin cũ, khung highlight và các tin sau nó.
- printAll với viewport BLIT có thể cho vùng trắng; đổi SIMPLE_SCROLL_MODE tạm khi
  chụp hiện đúng. Đây là artifact renderer offscreen của driver, không phải thiếu
  lịch sử hoặc bỏ qua quyền. Driver nay dùng SIMPLE khi printAll và khôi phục mode
  trong finally; không thay chế độ cuộn runtime của ChatPanel.
- Bằng chứng chẩn đoán `.local/e2ee-v2/blockers-gui-native/03-native-jump.png` và
  `03-simple-jump.png`. Ảnh native đã được xem trực quan, không chỉ đọc dòng PASS.
- Thao tác vẫn là driver component trên EDT; không gọi đó là một người đã thử
  chuột/thẻ tab/DPI thủ công. Native sky helper vẫn lỗi kernel assets; Robot ở đây
  chỉ chụp chính cửa sổ app test, không inject input hay thao tác ứng dụng khác.

### SQL và diễn tập PostgreSQL 17

08/09 nay SET LOCAL search_path public và timeout, revoke ALL từ PUBLIC và các API
roles tồn tại (anon/authenticated/service_role), ENABLE RLS **trước COMMIT tạo bảng**.
10 là hardening lặp an toàn cho DB đã có bảng. Không xóa row, thêm policy cho API,
đổi schema social/admin hoặc sửa default privileges toàn schema public.
Server hiện là owner/BYPASSRLS; nếu đổi DB role phải chốt grant/policy tối thiểu riêng.

PostgreSQL **17.12** portable lấy từ [EDB](https://www.enterprisedb.com/download-postgresql-binaries),
checksum SHA256 đối chiếu file phát hành:
`a2cd8a774389347b70be7748ac4a37ef43cb6ee539c5fc3e85ae264b15e4a04c`.
Chỉ cluster local mới `.local/e2ee-blockers-pg17`; không download/restore dữ liệu Supabase.

Lệnh đã chạy:

```powershell
# PGPASSWORD đọc từ file test riêng, không truyền trong argument/log.
& script/test-e2ee-migrations.ps1 -PgBin .local/postgresql17/pgsql/bin -Port 55432 -RunName blockers07
```

PASS ở `.local/e2ee-blockers-migration17-07.log`:

1. Fresh private DB có schema 01/02/03/05/06/07 và fixture legacy tường minh, không 00/90.
2. pg_dump17 -Fc trước migration; restore -1 --exit-on-error vào DB trống khác;
   đối chiếu mọi row count/hash, sequence value/is_called, constraints, ACL/RLS.
3. Giả lập default grants permissive (kể cả PUBLIC/service_role BYPASSRLS), chạy
   08→09; 5 bảng có RLS, 3 API roles không có bất cứ quyền nào trong 7 quyền bảng.
   SET ROLE rồi SELECT thực sự bị từ chối, không chỉ kiểm flags catalog.
4. Chạy lại 08→09→10 không đổi data/schema/quyền; backup sau và restore nguyên transaction
   sang DB trống khác, đối chiếu lại. Inject chia 0 trước COMMIT của 08: toàn bộ DDL
   crypto rollback, baseline không đổi. Legacy message/flag được giữ.
5. Restore đầy đủ DB E2EE local có ciphertext/manifest/capsules từ PG16 sang PG17;
   backup trước/sau 10, restore sau hardening vào chatme_e2ee_hardened_restore_test.
   Hash/count mọi bảng và tất cả sequence khớp (`core-before/after/restored.txt`
   trong `.local/e2ee-migration-blockers07`). Khóa riêng vẫn chỉ ở vault mã hóa client.

Harness so ACL theo acldefault vì NULL và ACL owner-only tương đương; chỉ normalize
cast/ngoặc của 8 CHECK enum đã biết do PostgreSQL deparse varchar[]::text[] khi restore.
Giữ nguyên tên cột/toán tử/giá trị enum và mọi constraint khác. Lần blockers01–06
phát hiện các khác biệt biểu diễn hoặc lỗi harness; không được coi chúng là PASS.
Backup fixture có ACL thư mục chỉ current Windows user, checksum được lưu; không
đưa backup/config/vault vào Git. Đây là diễn tập bản sao local, chưa phải restore
production Supabase, chưa mô phỏng toàn bộ extension/role/policy của dịch vụ đó.

Thứ tự trình Thành/Vy: review 08/09/10 + role/grants → xác nhận backup và restore
ở môi trường vận hành → preflight live read-only → cửa sổ migration có timeout →
08,09 (và 10 nếu DB đã dùng bản cũ) → kiểm quyền và baseline → pilot opt-in đã duyệt.
Không seed, không bật mặc định. Rollback trước encrypted writes ưu tiên giữ bảng
additive/gate tắt; sau encrypted writes giữ metadata/vault, dừng writes và forward-fix,
không DROP crypto hay downgrade plaintext. Restore toàn DB/PITR vẫn cần cả nhóm duyệt.

### Kết quả kiểm tra bản sửa blocker

Toàn bộ nguồn Java đã sửa chạy từ `.local/e2ee-blockers-copy`, không dùng config
Supabase. Hai cluster PG17 mới: 55433 cho chatme_phase1_test/chatme_e2ee_test;
55432 chỉ phục vụ SupabaseTransferTest vốn hardcode đích local. Nhờ vậy lần cuối
chạy **một lượt đủ 268 ca gốc + 2 ca cleanup = 270 PASS, 0 failure/error/skip**.

```powershell
# CHAT_TEST_DB_URL=jdbc:postgresql://127.0.0.1:55433/chatme_phase1_test
.\mvnw.cmd -o -B clean verify '-Dmaven.compiler.release=17' '-Djvm=<Temurin17>/bin/java.exe'
```

Log `.local/e2ee-blockers-full-final.log`, Surefire XML trong
`.local/e2ee-blockers-copy/*/target/surefire-reports`; JVM 17.0.21.1 thực sự,
compiler hiện có dùng --release 17. Build/package toàn reactor PASS. Đóng gói
lại sau thay đổi comment cleanup, `.local/e2ee-blockers-final-package.log` PASS;
không dùng skipTests làm bằng chứng test xanh.

Gate lõi JAR Java17/ServerApp/PG17 đã hardening **PASS** ở
`.local/e2ee-v2/blockers-core-final/acceptance.log`, gồm persistence, offline,
ADD/REMOVE, malformed/cipher/signature/key/save failure, concurrency/idempotency và
biên 100000 tin/epoch. Filler đã xóa; không đụng Supabase hoặc reset DB dùng chung.

Gate GUI cuối cùng **PASS** ở `.local/e2ee-v2/blockers-gui-final/acceptance.log`:
hai/ba UserApp standalone Java17 + ServerApp thật + PG17 đã harden; restart,
offline/sync/ACK, search/paging/jump, ADD/REMOVE/LEAVE, candidate reconciliation và
người mất quyền thử mọi khóa cũ không giải mã được tin mới. Đã mở và xem trực quan
**cả** `03-local-search-jump.png` (printAll đã sửa) và `03-native-jump.png` (màn hình
thật): thấy đúng nội dung “E2EE GUI online đã xác minh”, viền highlight và các tin
kế tiếp, không còn vùng chat trắng. Snapshot hình học riêng có thể bắt row mới
ở kích thước 0 trước một layout kế tiếp; không dùng snapshot riêng đó thay cho
hai ảnh thực tế. Chuột/tab/DPI thủ công vẫn chưa kiểm tra, không gọi driver là manual.

Lệnh gate (sau package, class test driver được đóng vào acceptance client JAR):

```text
<Java17>/bin/java -cp server.jar;epoch-client.jar;admin.jar vn.chat.server.phase2.EpochAcceptance server.jar epoch-client.jar <private-run-dir>
<Java17>/bin/java -Dchat.e2ee.guiAcceptance=true -cp server.jar;epoch-client.jar;admin.jar vn.chat.server.phase2.EpochAcceptance server.jar epoch-client.jar <private-run-dir>
```

E2EE_DB_URL luôn cố định localhost:55433/chatme_e2ee_test; password fixture chỉ qua
environment riêng. SHA256 toàn bộ nguồn Java đang diff khớp nguồn build/gate.
AI log giữ nguyên SHA256 `13CC53B5948BB47701CEA5355FAA9DA666EA502254CA97592E05E2B908E2E41D`.
Không stage, commit/push, thay config dùng chung hoặc bật gate mặc định.

Kiểm tra thêm role migration owner **NOSUPERUSER, BYPASSRLS** trên bản sao cấu trúc
tham chiếu Supabase trong PG17 (`chatme_e2ee_owner_check_test`): 08/09 PASS, đủ 5
bảng có RLS; `.local/e2ee-owner-check.log`. Đây là diễn tập quyền owner, không phải
cấp role/grant mới trên Supabase.

Chỉ còn các điều kiện vận hành phải review trước dùng chung: Thành duyệt SQL/role,
backup/restore ở môi trường vận hành và preflight live mới; Vy review lifecycle
vault/session; phân phối cùng version JAR và onboarding fingerprint/kho một thiết
bị mỗi account. Manual chuột/tab/DPI và khôi phục toàn bộ backup vault cũ để gửi tiếp
chưa được nghiệm thu. Không tự bật E2EE mặc định để thay thế các bước đó.

Bốn file mới bổ sung vào danh sách commit E2EE (tổng 32, vẫn loại AI log/.local):

```text
server/src/test/java/vn/chat/server/phase1/PostgresAdminGroupTest.java
server/src/test/java/vn/chat/server/phase2/EpochClientCloseTest.java
script/10_e2ee_acl_rls.sql
script/test-e2ee-migrations.ps1
```

File thay đổi riêng lượt sửa blocker: RemoteChatData, EpochClient, ChatPanel,
MessageSearchDeletePanel; PostgresAdminGroupTest, EpochClientCloseTest, UserAppProbe,
EpochGuiAcceptance, EpochAcceptance; SQL08/09/10, test-e2ee-migrations.ps1,
PROTOCOL_V2 và tài liệu review. Các thay đổi E2EE từ lượt trước và AI log được giữ.
