# Tìm kiếm U09/U10 V2 — bốn tab và kết quả theo hội thoại

## Luồng giao diện

Ô ngoài giữ placeholder **Tìm người, nhóm, tin nhắn**. Khi có từ khóa, thay các
bộ lọc danh sách thường bằng bốn tab:

1. **Tất cả** (mặc định): tìm tên người và nhóm trong các hội thoại hiện có.
2. **Người**: chỉ DIRECT có tên khớp.
3. **Nhóm**: chỉ GROUP có tên khớp.
4. **Tin nhắn**: lúc này mới gọi tìm nội dung; mỗi dòng là một hội thoại và số tin
   khớp trong hội thoại đó. Không tải toàn bộ các trang tin để đếm trên client.

Ba tab tên không gọi MESSAGE_SEARCH_ALL, không gọi USER_SEARCH để tìm tài khoản
mới. Thay từ khóa khi đang ở tab Tin nhắn vẫn giữ tab; xóa từ khóa trở lại danh
sách và lần tìm mới mặc định Tất cả. Debounce 350 ms chỉ áp dụng tìm nội dung.

Chọn dòng số đếm mở đúng hội thoại ở giữa và panel bên phải, giữ nguyên từ khóa,
tự tìm chi tiết chỉ trong hội thoại vừa chọn. Các dòng số đếm vẫn ở bên trái.
Chọn một tin cụ thể tải vùng quanh tin, cuộn/highlight; server kiểm lại quyền và
visibility. Đóng panel giữ nguyên hội thoại/focus. Kính lúp trong chat mở cùng
panel với phạm vi cố định, có Xóa từ khóa và bộ lọc người gửi/ngày.

Kết quả bám chiều rộng viewport, căn trái; tên dài, thông báo lỗi và snippet được
xuống dòng. Timeout/lỗi một nguồn được báo là kết quả chưa đầy đủ, không coi đó là
0 kết quả. Retry do người dùng bấm; callback cũ bị loại theo generation/lifecycle.

## Bổ sung tương thích MESSAGE_SEARCH_ALL

Không đổi command hoặc schema. Chế độ cũ vẫn trả `messages`. Chế độ gộp mới:

```json
{"keyword":"bình","groupByConversation":true,"limit":20}
```

```json
{"conversations":[{"conversationId":123,"conversationTitle":"Nhóm học",
"matchCount":23,"lastMatchAt":"2026-12-13T12:00:00Z","lastMessageId":456}],
"nextCursor":null,"encryptedExcluded":true}
```

- `groupByConversation` phải boolean; true chỉ dùng với MESSAGE_SEARCH_ALL.
  Không nhận conversationId. Các bộ lọc keyword/senderId/fromDate/toDate vẫn AND,
  keyword là chuỗi con, không phân biệt hoa/thường nhưng phân biệt dấu.
- `limit` 1–50 hội thoại/trang; client dùng 20. Chỉ trả nhóm có count > 0.
- Thứ tự theo `(created_at,id)` của tin khớp mới nhất giảm dần. Cursor UUID gắn
  actor, connection và bộ lọc, TTL 5 phút, tối đa 1024 cursor gộp trên server.
- Snapshot chỉ lưu ID tin và ID hội thoại, không cache plaintext trong cursor.
  Trang tiếp theo gửi cùng keyword/bộ lọc/groupByConversation và cursor.
  ID hội thoại và tin mới không được thêm vào snapshot. Trước khi trả từng trang,
  kiểm lại quyền/visibility của toàn bộ ID tin snapshot bằng query theo lô; số
  đếm có thể giảm nếu tin bị xóa/thu hồi/clear hoặc mất quyền. Hội thoại không còn
  kết quả bị bỏ; cursor tiến tới kết thúc, không tạo vòng trang rỗng.
- Actor ACTIVE lấy từ session; membership hiện tại; loại tin đã xóa phía actor,
  trước cleared_before và đã thu hồi. Mất bạn/block không tự xóa quyền xem cũ.
- INVALID_REQUEST: payload/cursor sai bộ lọc/phiên; CONFLICT: cursor hết hạn hoặc
  item không vừa frame; LOCKED_ACCOUNT/UNAUTHENTICATED theo phiên/tài khoản.
  Tất cả response vẫn <= 8192 ký tự, không cắt nội dung tin hoặc bỏ qua item quá lớn.
- Server/UserApp cần cùng bản mới. Không có fallback về mock hoặc tìm plaintext
  cho nhóm E2EE khi server/khóa lỗi.

## E2EE và legacy

Tên nhóm tìm như thường. Nội dung GROUP_EPOCH_V1 chỉ tìm lịch sử đã giải mã trong
kho hiện hành trên máy và còn được server cho phép xem; số đếm cũng chỉ thuộc
phạm vi đó. Chưa mở kho/lỗi khóa được báo rõ là thiếu kết quả. Khi chọn hội thoại,
chi tiết được tìm lại và kiểm quyền; count không thay thế kiểm tra này.

Ô ngoài gửi từ khóa lên server cho phần tin thường, đồng thời tìm E2EE tại máy;
không hiển thị chú thích E2EE thường trực theo yêu cầu giao diện mới. Kính lúp bên trong nhóm E2EE xử lý từ khóa tại máy.
Server không nhận plaintext E2EE để tìm hoặc xây index. LEGACY_PLAINTEXT không
được coi là E2EE chỉ dựa vào cờ is_encrypted; tìm server phân biệt bằng e2ee_groups.
Server vẫn chạy được khi database chưa có bảng E2EE.

## Xử lý độ trễ

RemoteChatData không tải lại CONVERSATION_LIST trước mỗi lần tìm tin thường.
Mỗi snapshot/trang tìm dùng query theo lô, thay cho query từng kết quả. Vẫn giữ
Unicode lower(Locale.ROOT) để không phụ thuộc locale PostgreSQL và không làm sai
quy tắc phân biệt dấu. Không cần migration/index plaintext mới.

Deadline riêng tìm kiếm/context là 20 giây; các request khác giữ deadline cũ.
Timeout được phân biệt với mất kết nối, không tự đóng socket hay retry mutation.
Việc tăng deadline chỉ là dư địa mạng; thay đổi chính là bỏ truy vấn danh sách
thừa, bỏ N+1 và chỉ tìm nội dung khi bấm tab Tin nhắn.

Đo read-only trên DB cấu hình ngày 13/12/2026, không thay dữ liệu/schema:
keyword Cường, query nội dung mới 1 lần ~108 ms; đường cũ 2 lần ~198 ms (1 hit);
phần tải lại metadata 7 hội thoại thừa ~5055 ms. Đây là thời gian JDBC đo riêng,
không phải cam kết độ trễ GUI hay toàn mạng. Log .local/search-tabs-readonly-timing-final.log.

Tài liệu này tách riêng để giữ nguyên sửa đổi A03 local trong PROTOCOL_V2.md.
Thành review phần MESSAGE_SEARCH_ALL gộp và SQL theo lô; Vy review thay đổi nhỏ
phân loại timeout/deadline trong ClientRuntime. Chưa áp dụng DDL lên Supabase,
chưa đổi cờ E2EE mặc định, chưa thay AI log.

## Kết quả kiểm tra đã chạy

- Java 17 thật, PostgreSQL 17 local riêng: 14 test tập trung PASS (1 UI lỗi hẹp,
  7 search, 3 mở chat/timeout, 3 DTO receipt); không failure/error/skip.
  `.local/search-tabs-final-tests.log`. Test timeout giữ response hơn deadline
  20 giây, xác nhận lỗi timeout đúng loại và WHOAMI vẫn dùng được sau đó.
- Gate hai UserApp JAR/ServerApp/PostgreSQL local PASS:
  `script/test-e2ee-local.ps1 -Gui -RunName search-four-tabs-20261213`.
  E2EE đếm 23 tin trong một hội thoại, chọn dòng số đếm mở chi tiết
  phân trang 20 + 3; nhảy/highlight, restart/offline và membership hồi quy qua.
  Đã xem ảnh render `03-global-count-and-details.png` trong thư mục gate.
- Sau chỉnh min-width wrapper panel phải, chạy lại 2 test UI/layout PASS;
  đã xem ảnh `server/target/search-ui/four-tabs-counts-details.png` thấy 4 tab,
  số đếm, panel chi tiết và tin được highlight. Log
  `.local/search-tabs-layout-final.log`.
- Đóng gói reactor thành công, `.local/search-tabs-package-final.log`.
  Chưa kiểm chuột/DPI thủ công hoặc hai GUI trên Supabase chung.
  Probe Supabase chỉ read-only/rollback, không ghi dữ liệu/schema hay seed.

## Điều chỉnh loading và receipt theo yêu cầu giao diện

- Dùng skeleton cho danh sách hội thoại/bạn bè đang nạp, thread đang mở,
  kết quả tìm và người gửi đang tải, phân trang lịch sử và thông tin receipt.
  Skeleton chỉ chạy animation khi hiển thị, dừng timer khi bị ẩn/tháo khỏi UI.
  Chữ chờ tải chỉ giữ ở accessible name cho trình đọc màn hình.
- Bỏ khoảng đệm dưới ô tìm ngoài và quanh hàng tab/tiêu đề kết quả; ẩn hẳn vùng
  chú thích khi không có lỗi. Không hiển thị các giải thích E2EE thường trực;
  vẫn báo lỗi thật/thiếu khóa và giữ nguyên đường tìm E2EE local, không fallback.
- Chỉ hiện trạng thái dưới tin cuối cùng của hội thoại nếu tin đó do actor gửi.
  Không dùng “tin cuối trang đang tải” làm tin cuối toàn hội thoại. Context còn
  afterCursor không hiện inline receipt. Tin cuối do người khác gửi thì không có
  receipt inline nào. Placeholder thu hồi vẫn theo tác giả/thứ tự tin như cũ.
- Chỉ tự tải receipt cho tin đủ điều kiện inline; tin cũ tải đúng một ID ở nền
  khi mở menu Thông tin tin nhắn. Dialog có skeleton, chặn callback cũ và đóng
  khi mutation làm mất hiệu lực dữ liệu. Không đổi nghiệp vụ ACK delivered/read.
- Hồi quy Java 17 + PostgreSQL 17 local: 14 test tập trung qua, gồm mở info tin
  cũ, người kia gửi cuối, context cũ, skeleton và dừng animation. Log
  `.local/skeleton-receipt-tests.log`. Chưa kiểm chuột thủ công.

Gate hai UserApp/JAR thật với PostgreSQL local đã qua tại .local/skeleton-tail-e2ee-gui.log; sau chỉnh căn phải skeleton trạng thái và cleanup dialog, chạy lại 2 test UI/receipt qua và đóng gói UserApp thành công (.local/skeleton-tail-final-ui.log, .local/skeleton-package-final.log). Chưa nghiệm thu chuột thủ công.

## Panel tìm trong hội thoại theo Figma

- Ô từ khóa có kính lúp thao tác Tìm và Xóa trong cùng khung, tìm tự động sau
  350 ms hoặc nhấn Enter. Hai chip Người gửi/Ngày gửi cùng một hàng Lọc theo.
- Người gửi mở popover có ô lọc tên, avatar, Bạn, danh sách người gửi hợp lệ đã
  tải, Tải thêm người gửi và Tất cả người gửi. Chọn người gửi áp dụng ngay;
  giữ phân trang facet hiện có và điều kiện AND với keyword/ngày.
- Ngày gửi mở khoảng từ/đến, Áp dụng và Xóa ngày đã chọn. Mỗi ô có lịch tháng,
  chuyển tháng, chọn ngày và Xong. Giá trị gửi API vẫn là yyyy-MM-dd. Sửa rồi
  đóng popover không tự áp dụng; mở lại lấy khoảng đã áp dụng. Kiểm ngày trước
  khi gửi API. Gợi ý thời gian có Tất cả thời gian, Hôm nay, 7 ngày qua và
  30 ngày qua (tính cả hôm nay theo Asia/Ho_Chi_Minh). Popup đổi kích thước ngay
  khi chuyển màn để không cắt nút Xong.
- Skeleton danh sách có lề ngang 16 px như nội dung thật. Resize hoặc mở panel
  tìm kiếm không được kết thúc loading lịch sử; chỉ kết quả tải lịch sử thành
  công mới cho phép hiện trạng thái hội thoại rỗng. Lỗi tải hiển thị lỗi riêng.
- Nhảy tới tin thực hiện layout và cuộn tới hàng đã highlight trước khi vẽ;
  callback cuộn cũ không được ghi đè lượt render mới.
- Giữ skeleton, phạm vi cố định, event/lifecycle, phân trang và nhảy/highlight.
  Đóng panel ẩn popover và dừng debounce; không đổi protocol/schema hoặc AI log.
- Java 17/PostgreSQL 17 local: 8 test tìm kiếm/layout qua trong
  .local/conversation-search-figma-final-tests.log; kiểm GUI cuối riêng 1/1 qua,
  .local/conversation-search-figma-visual-final.log. Đã xem render các popover bằng
  đúng AppTheme; helper render cả popup riêng của FlatLaf, không chụp app khác.
  Chưa nghiệm thu chuột thủ công. UserApp package thành công tại
  .local/conversation-search-figma-package.log.

Kiểm tra bổ sung skeleton/lịch ngày: 12/12 test tập trung PASS trên Java 17 và
PostgreSQL 17 riêng (2 test user, 10 test server), không có test bị skip.
Log: `.local/search-calendar-release-tests.log`. Đã xem render popup lịch trong
ChatPanel; nút Xong hiển thị trọn, hai ca nhảy tin kiểm tra vùng nhìn thấy và
highlight. UserApp package PASS tại `.local/search-calendar-release-package.log`.
Đây là kiểm tra bằng Swing driver/printAll, chưa nghiệm thu chuột thủ công.
