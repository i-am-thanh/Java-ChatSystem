# Thao tác quan hệ trong chat và emoji (Trang, 2026-12-16)

## Bộ lọc người gửi: Bạn và căn giữa avatar

- Client ghim mục Bạn sau Tất cả người gửi cho DIRECT/GROUP, từ lúc khởi tạo
  và sau refresh facet. Khử trùng theo user ID khi server trả actor ở trang sau;
  nếu actor có trong response thì cập nhật username/tên để vẫn tìm theo username.
  Đây là tùy chọn UI theo session, không đổi contract facet server chỉ trả tác
  giả có tin còn tìm được. Nếu không có tin phù hợp, lọc Bạn trả kết quả rỗng.
- Bọc Avatar 24px bằng GridBagLayout để không bị BorderLayout kéo cao 30px rồi
  vẽ lệch về mép trên. Tâm avatar và label cùng y=21 trong hàng cao42px.
- `.local/self-sender-final.log`: PostgresMessageSearchTest trên Java17/PG17
  riêng. Ca mới mở group chưa có tin actor, kiểm đúng một Bạn đầu danh sách,
  chọn gửi senderId actor, đo tâm hai component; hồi quy sender facet phân trang,
  LOCKED/đã rời, keyword/date và nhảy tin. Driver cũ chờ nút READY hiện trước
  khi bấm thay vì chỉ chờ số phần tử model (model cũ có thể còn trong LOADING).
- Đã xem ảnh `server/target/search-ui/group-sender-self.png`; chưa thao tác chuột
  tay. File sửa: MessageSearchDeletePanel, PostgresMessageSearchTest và tài liệu
  này. Build `.local/self-sender-package.log`. Không sửa protocol/server/schema,
  dữ liệu Supabase, AI log; không commit/push.

## Căn giữa kết quả, kéo panel tìm kiếm, danh mục emoji

- SearchResultRow căn avatar theo chiều cao hàng, căn cụm tên/preview theo số
  dòng thay vì baseline cố định sát mép trên. Áp dụng cả global và trong chat.
- JSplitPane lồng giữa chat và searchDock, divider 6px, panel tìm tối thiểu260px;
  đóng panel gắn lại content vào split chính, giữ selectedId và hai khung cũ.
- Emoji bỏ dropdown, dùng tám nút danh mục có icon/tooltip ở đáy; tiêu đề mục và
  ô từ khóa phía trên. Giữ catalogue, gần đây và Unicode/ảnh màu hiện có.
- `.local/search-divider-tests.log`: 13/13 PASS Java17/PG17 riêng: emoji5,
  MessageSearch7, TwoUserApp1. Kiểm tìm/nhảy/lọc/quyền, chọn danh mục/gần đây,
  resize hai splitter rồi đóng tìm kiếm không đổi selectedId. Driver, chưa kéo
  chuột tay. Đã xem ảnh `.local/search-row-centered.png`,
  `server/target/milestone5/emoji-picker.png`, `chat-search-divider.png`.
- File: ChatPanel, SearchResultRow, EmojiPicker, UserAppProbe, TwoUserAppChatTest,
  tài liệu này. Build `.local/search-divider-package.log`. Không AI log/commit/
  push, không sửa dữ liệu Supabase. Gửi ảnh chỉ trao đổi: nên có attachments
  metadata liên kết message và file trong Storage; chưa triển khai/đổi schema.

## Danh tính người nhận trong Thông tin tin nhắn

- Receipt query đơn và batch JOIN users để trả `recipientName`: full_name,
  fallback username. Không suy tên từ conversation cache; nhóm/recipient đã rời
  hoặc LOCKED vẫn lấy đúng tên. Không thêm request cho từng người.
- RemoteChatData ưu tiên tên từ response khi ghép receipt; live event không có
  tên giữ tên đã tải. Dialog dùng ReceiptDetail.name cho tên và avatar chữ cái
  như các nơi khác trong app; không bổ sung ảnh đại diện thật hoặc đổi schema.
- `.local/receipt-names-tests.log`: 18/18 PASS Java17/PG17 riêng (ChatOpening 7,
  ChatRead 11). Test mới đối chiếu tên DIRECT đơn/batch và GROUP có recipient
  LOCKED/đã rời. Giữ các kiểm phân trang, frame, kiểm quyền hiện có.
- `.local/receipt-names-final.log`: kiểm lại ChatOpening + EmojiCatalogue sau
  bỏ callback nội dung khi chỉ đổi style emoji (tránh gọi phiên đã đóng).
- File: ChatReadRepository, RemoteChatData, ChatPanel (listener style-only),
  PostgresChatOpeningTest, PROTOCOL_V2, tài liệu này. Build JAR log
  `.local/receipt-names-package.log`. Không thay receipt timestamp, phân quyền,
  dữ liệu Supabase, AI log; không commit/push.

## Preview một dòng và kéo độ rộng hai khung

- SingleLinePreview vẽ một dòng, đo theo chữ/ảnh emoji, thêm dấu … khi thiếu
  chỗ. Dùng cụm Unicode `\X`, không cắt đôi emoji ZWJ/ký tự ghép. Bỏ text pane
  wrap nhưng bị ép cao 20px gây lộ một phần dòng thứ hai. Tên và preview căn trái;
  tên dài dùng ellipsis của JLabel. Tooltip giữ nội dung đầy đủ.
- ChatPanel dùng JSplitPane: đường chia kéo ngang 6px giữa danh sách và chat,
  mặc định 320px; danh sách tối thiểu 260px, chat tối thiểu 340px khi đủ không
  gian. Độ rộng giữ trong vòng đời panel, không ghi Preferences hoặc DB.
  Panel tìm trong hội thoại vẫn nằm bên phải như trước.
- `.local/preview-split-final.log`: 12/12 PASS Java17/PG17 riêng, gồm preview/
  emoji, PostgresChatOpeningTest và hai UserApp; đổi width 280/420 giữ selectedId.
  `.local/preview-split-visual.log` kiểm lại bản cuối với tin dài và ảnh
  `server/target/milestone5/preview-single-line.png`. Driver, chưa kéo chuột tay.
- File: ChatPanel, SingleLinePreview (mới), EmojiCatalogueTest, UserAppProbe,
  TwoUserAppChatTest và tài liệu này. Không sửa server nghiệp vụ, AI log,
  Supabase, schema; không commit/push. Build `.local/preview-split-package.log`.

## Khung thông báo khi bị khóa gửi

- Thay toàn bộ composer/tools/emoji/send bằng footer thông báo căn giữa; không
  đưa reason kỹ thuật về account/membership ra giao diện. Lịch sử vẫn giữ.
  Chủ động chặn có nút Bỏ chặn toàn chiều rộng; bên còn lại không có nút này.
  Bỏ chặn dùng luồng xác nhận/API hiện có, không tự khôi phục friendship.
- Thêm `directState` vào C ở read DTO server, nhất quán cả OPEN và LIST:
  READY/BLOCKED/BLOCKED_BY_PEER/NOT_FRIENDS/UNAVAILABLE. Batch thêm projection
  own_block trong cùng SQL, không quay lại N+1. Không thay FriendService của Vy,
  không đổi quyền gửi, schema hoặc dữ liệu cũ.
- `.local/blocked-footer-final.log`: 12/12 PASS Java17/PostgreSQL17 riêng,
  PostgresChatReadTest + hai UserApp qua driver. Kiểm footer cả hai bên, nút chỉ
  bên chủ động chặn, bấm Bỏ chặn ngay footer, DB bỏ block nhưng không kết bạn;
  server tiếp tục từ chối gửi, lịch sử giữ. `.local/blocked-footer-visual.log`
  kiểm lại sau bật riêng HTML label (ChatStyles mặc định html.disable=true).
- Ảnh `server/target/milestone5/blocked-footer-A.png`, `blocked-footer-B.png`;
  build `.local/blocked-footer-package.log`. Chưa kiểm chuột thủ công.
  Giữ diff local/AI log, không mutation Supabase, không commit/push.

## Thanh tiêu đề tùy chỉnh theo lựa chọn mới của Trang

- Thay lựa chọn title bar native bên dưới: cửa sổ Bảo mật không có decoration
  Windows; giữ duy nhất heading Bảo mật/nút X kiểu app. Kéo bằng heading hoặc
  chữ tiêu đề thông qua mouse press/drag/release, chặn vị trí trong vùng làm
  việc màn hình; mở Nâng cao vẫn fit kích thước/vị trí, Escape và X đóng được.
- UserAppProbe securityCheck thực sự phát MouseEvent vào heading (không chỉ
  gọi setLocation), kiểm cửa sổ đổi vị trí, không có native decoration, mở rộng
  không tràn và X dispose. TwoUserAppChatTest kiểm các điều kiện trên.
- Kiểm tra Java17/PG17 riêng: `.local/security-custom-title-tests.log`; bao gồm
  hồi quy 4 test emoji (canh dòng emoji mới/lặp/ZWJ, màu, edit, catalogue).
  Không thao tác chuột thủ công hoặc cập nhật Supabase. Giữ AI log và diff local.

## Canh dòng emoji khi chèn liên tiếp

- Emoji mới có thể tạo element `icon` do kế thừa thuộc tính chèn của Swing,
  trong khi emoji cũ là element `content`. Trước đây chúng dùng hai View khác
  nhau, làm icon cuối lệch 4px. Cả hai nay dùng cùng renderer, baseline, span ảnh
  và cách đo tab/partial span. Phân biệt run theo vị trí để emoji giống nhau
  liên tiếp không gộp thành một hình; cập nhật lại metric sau khi trang trí.
- `.local/emoji-baseline-tests.log`: 4/4 PASS Java17. Test chèn liên tiếp 5 emoji
  gồm lặp/ZWJ, kiểm đúng 5 allocation rộng 18px có cùng tọa độ y và giữ Unicode;
  kiểm pixel màu, sửa văn bản và catalogue vẫn PASS. Không chạy lại bài hai
  UserApp/DB trong lượt sửa renderer nhỏ này.
- Build JAR: `.local/emoji-baseline-package.log`. File sửa: EmojiTextPane,
  EmojiCatalogueTest và tài liệu này. Không sửa AI log, commit hoặc push.

## Sửa sau ảnh dùng thử: tiêu đề, nền nhập, emoji trong bubble

- Bỏ heading/close nội dung bị lặp với title bar native của Bảo mật; giữ title
  bar duy nhất để kéo/resize. Nút, label và nền phần nâng cao dùng ChatStyles.
- Viewport JScrollPane của ô nhập đặt nền trắng rõ ràng, không dùng nền xám mặc
  định. Không thay trạng thái khóa gửi hoặc placeholder quyền gửi.
- EmojiTextPane dùng LabelView chuyên biệt: khi có thuộc tính icon phải vẽ PNG
  và đo theo kích thước ảnh. Chỉ đặt StyleConstants.IconAttribute trước đó không
  đủ làm Swing đổi LabelView mặc định, nên bubble vẫn vẽ font đen. Giữ nguyên
  Unicode để copy/gửi/E2EE, thay đổi chỉ ở renderer.
- `.local/emoji-paint-final.log`: 5/5 PASS Java17/PG17 riêng (3 kiểm catalogue/
  edit/paint + 2 bài hai UserApp). Test paint đếm pixel vàng thực sự trong ảnh
  tin nhắn; không chỉ kiểm tra thuộc tính icon như trước. Hai UserApp kiểm menu,
  online/offline/read/nhóm/mất kết nối và bounds cửa sổ bảo mật bằng driver.
- `.local/emoji-paint-visual.log`: lượt tập trung bản style cuối và lưu ảnh
  `server/target/milestone5/colored-message-A.png`, `colored-message-B.png`.
  Chưa thử chuột thủ công, không mutation Supabase, không AI log/commit/push.

## Sửa hiển thị và menu sau dùng thử

- Thay hiển thị phụ thuộc font bằng ảnh Twemoji 15.1.0 PNG đóng gói offline,
  CC BY 4.0, attribution/license trong resources/licenses; không gọi CDN.
  ColorEmoji tải nền, EmojiTextPane trang trí Unicode bằng icon: ô soạn, bubble,
  preview giữ nguyên văn bản để gửi/copy; không thay nội dung lưu DB/E2EE.
- Menu DIRECT tải trạng thái trước khi tạo/mở popup. Loại lỗi callback kiểm
  `menu.isVisible()` khi menu chưa mở khiến hai thao tác mãi disabled. Chỉ hiện
  Chặn hoặc Bỏ chặn, không gộp nhãn. Hủy kết bạn chỉ bật khi thật sự còn bạn.
- Bảo mật giữ kiểu chữ/nền trắng của app, tab có cuộn; cửa sổ có thanh tiêu đề
  native để kéo/resize. Khi mở Nâng cao, kích thước/vị trí được chặn trong vùng
  làm việc màn hình hiện tại (trừ taskbar). Không thay cơ chế khóa hoặc TOFU.
- `.local/color-chat-final.log`: 4/4 PASS Java17/PG17 riêng, hai UserApp thật
  và ServerApp qua driver. Bấm menu ba chấm thật rồi hủy/chặn/bỏ chặn; kiểm
  FORBIDDEN, lịch sử giữ; emoji chọn/tìm/gần đây, Unicode ZWJ, icon gắn trong
  document không đổi text. Kiểm cửa sổ bảo mật có decoration, mở rộng vẫn trong
  màn hình, có thể đổi vị trí. Chưa kiểm kéo chuột thủ công.
- Build JAR: `.local/color-chat-package.log`; không mutation Supabase, không
  AI log/commit/push. File bổ sung: ColorEmoji, EmojiTextPane, ảnh zip+licenses;
  cập nhật ChatPanel, EmojiPicker, E2eeKeysDialog và ba file kiểm tra tương ứng.

## Phạm vi

- ChatPanel nối FRIEND_REMOVE / USER_BLOCK / USER_UNBLOCK qua FriendBUS hiện có.
  Không đổi handler, DAO, transaction, protocol hay schema bạn bè của Vy.
- Menu DIRECT tải snapshot quan hệ ngoài EDT; hủy kết bạn chỉ bật khi còn bạn;
  hiển thị Chặn hoặc Bỏ chặn theo block do actor tạo. Nhóm không có menu này.
  Có xác nhận, ngăn thao tác lặp, bỏ callback tải trạng thái khi đã đổi hội thoại.
- Chặn hủy kết bạn; bỏ chặn không tự kết bạn. Giữ lịch sử. Event FRIEND_UPDATED
  làm mới quyền gửi trên các phiên theo listener sẵn có; server tiếp tục kiểm
  quyền gửi. Không thay chính sách tin trong nhóm chung hoặc nghiệp vụ spam.
- EmojiPicker dùng toàn bộ catalogue offline `com.vdurmont:emoji-java:5.1.1`
  (MIT), JSON-java override `20240303` (Public Domain) thay dependency 2017.
  Giấy phép đóng gói trong resources/licenses. Không tải emoji từ dịch vụ ngoài.
  Dữ liệu thư viện có hơn 1000 emoji; không tuyên bố gồm mọi emoji Unicode mới
  phát hành. Danh mục gom theo vùng Unicode, tìm tên/alias/tag tiếng Anh hoặc
  chính emoji; chưa có từ khóa tiếng Việt. Hiển thị dùng Segoe UI Emoji trên
  Windows, màu/glyph phụ thuộc font và Java. Không phải chức năng reaction.
- Chọn chèn Unicode tại con trỏ, không tự gửi. Preferences chỉ lưu tối đa 28
  emoji gần đây, không lưu nội dung tin hay tài khoản. Emoji đi theo MESSAGE_SEND
  hoặc mã hóa client E2EE hiện có; không có đường gửi plaintext riêng.

## File cần review

ChatPanel, EmojiPicker (mới), user/pom.xml, resources/licenses (mới);
UserAppProbe, TwoUserAppChatTest, EmojiCatalogueTest (mới); tài liệu này.
Vy review điểm gọi FriendBUS/menu DIRECT; không sửa source nghiệp vụ của Vy.
Các diff local của các mốc trước và AI log được giữ nguyên, không commit/push.

## Kiểm chứng đã chạy

- `.local/chat-social-final-tests.log`: 9/9 PASS trên Java 17 và PostgreSQL 17
  riêng (`chatme_phase1_test`), gồm EmojiCatalogueTest, PostgresChatOpeningTest,
  TwoUserAppChatTest. Không thử mutation trên Supabase.
- Sau chỉnh lưới popup, đọc/ghi Preferences ngoài EDT và tải catalogue trên worker:
  `.local/chat-social-emoji-final.log`: 3/3 PASS (catalogue + hai bài kiểm tra GUI).
  Hai UserApp và ServerApp là tiến trình Java17 độc lập, điều khiển bằng Swing
  driver, chưa thao tác chuột tay. Test mới chọn emoji từ danh mục, mục Gần đây,
  tìm alias `smile`, kiểm nội dung được chèn trước gửi, B nhận chuỗi Unicode gồm
  ZWJ gia đình. Hủy kết bạn, chặn, bỏ chặn từ chat; hai ô soạn khóa, lịch sử còn,
  server từ chối request gửi giả mạo FORBIDDEN; DB không tự khôi phục friendship.
  Hồi quy online/offline/read, lịch sử, nhóm, lifecycle và mất kết nối cũng PASS.
- Ảnh popup thật do driver render riêng component:
  `server/target/milestone5/emoji-picker.png`; đã xem lưới không kéo giãn hàng.
- Lệnh: `mvnw.cmd -o -B -pl server -am test
  -Dtest=TwoUserAppChatTest,EmojiCatalogueTest,PostgresChatOpeningTest
  -Dsurefire.failIfNoSpecifiedTests=false -Dmaven.compiler.release=17
  -Djvm=<Java17>/bin/java.exe`; CHAT_TEST_DB_URL/USER/PASSWORD trỏ DB riêng.
- Package: `mvnw.cmd -o -B -pl server -am package -DskipTests
  -Dmaven.compiler.release=17`, log `.local/chat-social-package.log`.
  Không tuyên bố đã chạy toàn bộ test dự án hoặc gate E2EE trong lượt này.
- `.local/chat-social-jar-probe.log`: PASS Java 17.0.21.1, standalone user JAR
  nạp được toàn bộ 1603 emoji và tìm alias đúng, gồm JSON-java và tài nguyên
  catalogue đã shade. Build package cuối PASS.

## Thử thủ công

Khởi động lại server và hai UserApp bằng `--config=config.properties` cũ.
Tài khoản A/B là bạn: trong DIRECT bấm menu ba chấm → Hủy kết bạn hoặc Chặn;
B mất quyền gửi nhưng vẫn xem lịch sử. A chọn Bỏ chặn; vẫn cần kết bạn lại mới
gửi được. Nút mặt cười mở bảng chọn; danh mục Tất cả hiển thị toàn catalogue.
Không cần migration mới. Không thay đổi cách mã hóa nội dung khi gửi emoji.
