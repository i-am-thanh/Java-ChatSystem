# AI USAGE LOG
---

## HƯỚNG DẪN CHO THÀNH VIÊN: CÁCH NHỜ AI TỰ ĐIỀN VÀO FILE NÀY

Mỗi khi bạn hoàn thành một tính năng với sự trợ giúp của AI (ChatGPT, Claude, Gemini, Antigravity, Copilot...), hãy gửi kèm câu lệnh sau để AI tự động chèn dòng log vào bảng của bạn:

```text
"Tôi vừa hoàn thành tính năng [...] cùng với bạn. Hãy đọc file ai-log/AI_USAGE_LOG.md và tự động thêm 1 dòng log mới vào bảng của [TV1 / TV2 / TV3] theo đúng các cột:
- Thời gian: (Thời gian hiện tại)
- Công cụ: (Tên AI và model bạn đang dùng)
- Mục đích: (Mô tả chức năng vừa làm)
- Prompt chính: (Tóm tắt prompt tôi đã hỏi)
- Nội dung AI hỗ trợ: (Code / Giải thuật bạn đã sinh)
- Đánh giá & Chỉnh sửa của tôi: (Tôi đã kiểm tra, sửa lỗi, chạy test ra sao)
- Commit ID: (Mã commit hoặc nhánh đang làm)"
```

---

## PHẦN 0: KHỞI TẠO DỰ ÁN & BỘ KHUNG KIẾN TRÚC BAN ĐẦU

| Thời gian | Thành viên | Công cụ AI | Mục đích / Yêu cầu | Prompt chính | Nội dung AI hỗ trợ | Đánh giá & Chỉnh sửa của Sinh viên |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `09/11/2026` | Cả nhóm | Antigravity (Gemini) | Thiết lập cấu trúc Maven Multi-Module, .gitignore, POM cha và các POM con | "Khởi tạo project skeleton Maven Multi-Module gồm common, user, admin theo Three-Layer Architecture" | Sinh mã `pom.xml`, cấu hình Java 17, FlatLaf, JFreeChart, JUnit 5, tạo thư mục 3 tầng | Kiểm tra `mvnw test`, đảm bảo biên dịch 0 lỗi, bổ sung hướng dẫn chạy trong README |
| `09/11/2026` | Cả nhóm | Antigravity (Gemini) | Đồng bộ bảng phân công công việc từ file Requirement | "Phân chia 14 module và 58 chức năng cho 3 thành viên cân bằng 33.3%" | Lập bảng ma trận phân công chi tiết [PHAN_CONG_CONG_VIEC.md](../docs/PHAN_CONG_CONG_VIEC.md) | Nhóm họp thống nhất vai trò TV1, TV2, TV3 theo thế mạnh từng bạn |

---

## PHẦN 1: NHẬT KÝ CỦA THÀNH VIÊN 1 ([TV1])
* **Họ và tên:** Vy  
* **MSSV:** 24127598
* **Phạm vi phụ trách:** Xác thực (U01-U03), Hồ sơ cá nhân (U04), Bạn bè (U05-U08), Quản lý User Admin (A01), Lịch sử Login (A02), tổng hợp báo cáo.

| STT | Thời gian | Công cụ AI | Mục đích / Yêu cầu | Prompt chính | Nội dung AI hỗ trợ | Đánh giá & Chỉnh sửa của Sinh viên | Commit / Nhánh |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| *Mẫu* | `10/11/2026` | *ChatGPT 4o* | *Validate mật khẩu mạnh U01* | *"Viết hàm regex kiểm tra pass >=8 ký tự có hoa thường số ký tự đặc biệt"* | *Sinh method isValidPassword trong AccountBUS* | *Đã thêm regex tiếng Việt, viết 4 unit test trong UserBusTest để kiểm tra* | `tv1/feat-auth-login` |
| 1 | `12/11/2026 16:10:43 (UTC+7)` | Codex (GPT-6) | Kiểm tra chạy thử hai app, duyệt model/enum và liệt kê dữ liệu mẫu còn thiếu cho U01-U08, A01, A02 | "Kiểm tra chạy thử app, duyệt model/enum; liệt kê dữ liệu mẫu còn thiếu cho U01 đến U08, A01, A02" | Sinh driver Java kiểm tra nghiệp vụ và thao tác Swing, script PowerShell chạy lại; duyệt 11 model/7 enum; lập [báo cáo TV1](../docs/review/tv1/TV1_KIEM_TRA_V1.md), lưu log và ảnh 10 màn hình; đề xuất bổ sung mẫu người chặn tài khoản demo, lời mời đã xử lý và nhiều lần đăng nhập | AI đã build thành công, chạy 4/4 test có sẵn đều qua, mở đủ 10 màn hình; kiểm tra bổ sung xác nhận 6 kỳ vọng nghiệp vụ chưa đạt và hai JAR thiếu dependency khi chạy độc lập. Chưa sửa mã nghiệp vụ/model; chưa ghi nhận sinh viên tự kiểm tra hoặc chỉnh sửa kết quả | Nhánh `main` |
| 2 | | | | | | | |
| 3 | | | | | | | |

---

## PHẦN 2: NHẬT KÝ CỦA THÀNH VIÊN 2 ([TV2])
* **Họ và tên:** Trang  
* **MSSV:** ...  
* **Phạm vi phụ trách:** Khung chat chính (U09), Tìm kiếm & xóa tin nhắn (U10), Nhóm trò chuyện & E2EE (U11), giao diện LLM & báo spam (U12), Quản lý nhóm Admin (A03), khung ứng dụng.

| STT | Thời gian | Công cụ AI | Mục đích / Yêu cầu | Prompt chính | Nội dung AI hỗ trợ | Đánh giá & Chỉnh sửa của Sinh viên | Commit / Nhánh |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| *Mẫu* | `11/11/2026` | *Claude 3.5 Sonnet* | *Vẽ bong bóng chat Swing U09* | *"Tạo custom JPanel vẽ tin nhắn có bo góc và phân biệt màu người gửi người nhận"* | *Code lớp BubbleMessagePanel kế thừa JPanel paintComponent* | *Chỉnh lại padding, gắn font tiếng Việt AppFont và sửa lỗi nhấp nháy khi cuộn* | `tv2/feat-chat-bubbles` |
| 1 | `12/11/2026 20:27 (UTC+7)` | Codex (GPT-6-sol) | Rà soát và xác minh giai đoạn 0 phần TV2 | "Rà soát code, model, dữ liệu mẫu; kiểm tra build và đường mở U10, U11, U12 gợi ý LLM, A03" | AI rà soát code/model/dữ liệu mẫu; `mvnw clean package` thành công theo kết quả kiểm tra trước đó; AI thao tác mở UserApp, AdminApp và các màn hình U10, U11, U12 gợi ý LLM, A03. | Trang sau đó tự mở app và xác nhận đường điều hướng tới U10, U11, U12 gợi ý LLM và A03; chưa kiểm tra nghiệp vụ bên trong các màn hình; không sửa mã nguồn. | `main`|
| 2 | `12/11/2026 21:02 (UTC+7)` | Codex (GPT-6-sol) | Chốt contract chat V1 và cập nhật điều hướng, receipt theo người nhận | "Chốt cách dùng Navigator, lọc lịch sử theo viewerUserId và trạng thái gửi/nhận/đọc riêng cho từng thành viên; cập nhật code, mock, SQL và ERD" | Đổi LoginFrame sang Navigator; thêm MessageReceipt; đổi ChatBUS.getMessages(conversationId, viewerUserId), lọc hội thoại/xóa riêng/clearedBefore; cập nhật gửi/đọc/giao trong mock, schema và seed receipt. | Build production thành công với test bị bỏ qua; `git diff --check` sạch. Chưa chạy SQL hoặc kiểm tra GUI sau thay đổi; | `main`|
| 3 | `18/11/2026 16:07 (UTC+7)` | Codex (GPT-6-sol) | Hoàn thiện contract TV2 cho V1 trước khi triển khai | "Đề xuất bổ sung contract TV2; sau khi Trang chốt, chỉ cập nhật CHAT_DATA_CONTRACT.md, chưa triển khai code." | Đối chiếu repo/Figma; bổ sung các quyết định D1–D11 về U09, U10, U11, A03 và giao diện tích hợp U12; ghi rõ phạm vi mock V1 và những thay đổi chưa triển khai. | Trang đã đồng ý toàn bộ lựa chọn đề xuất. AI đối chiếu nội dung trước/sau: giữ nguyên mục 1–4, thêm 134 dòng; đã trình bày diff để rà soát. Chưa triển khai code, build/chạy ứng dụng hoặc test. Các chi tiết chưa chốt được để mở và báo riêng. | `main` |
| 4 | `18/11/2026 18:19 (UTC+7)` | Codex (GPT-6.1-sol) | Triển khai U09 trên mock và chỉnh giao diện theo Figma | "Hoàn thiện riêng U09 theo contract; giữ GUI → BUS → DAO, không sửa nghiệp vụ TV1/TV3; chỉnh khung ChatMe, logo và các lỗi căn lề theo ảnh." | Bổ sung mở/tạo chat riêng, danh sách hội thoại, lịch sử, gửi tin và kiểm tra điều kiện bạn bè/block/ACTIVE; hiển thị receipt từng người nhận; thêm leftAt phục vụ kiểm tra thành viên hiện tại. Thay header/tab bằng sidebar ChatMe; dùng tài nguyên SVG và logo được cung cấp; chỉnh căn giữa ngày, tin nhận trái/tin gửi phải, giới hạn ô hội thoại và hạ vị trí Gợi ý AI. | Trang đã chạy lại ứng dụng và gửi ảnh phản hồi các lỗi UI. AI chỉnh mã theo ảnh, đọc lại diff và kiểm tra git diff --check không báo lỗi. Các menu U09 chưa đầy đủ theo Figma; chưa triển khai U10/U11/U12/A03. | `main` |
| 5 | `18/11/2026 20:07 (UTC+7)` | Codex (GPT-6.1-sol) | Hoàn thiện nhóm chat U11 trên mock V1 và chỉnh giao diện U09/U11 | "Triển khai U11 theo contract và SVG/Figma: quản lý nhóm, quyền Admin, rời nhóm, gửi tin nhóm; giữ phạm vi TV2, không sửa nghiệp vụ TV1/TV3. Rà soát mã hiện tại, nêu các lỗi chưa khớp, đợi duyệt và chỉnh sửa." | Bổ sung GUI → BUS → DAO cho tạo/đổi tên nhóm, thêm/xóa thành viên, gán/chuyển/tự gỡ Admin và rời nhóm; bảo vệ Admin cuối/người cuối. Dùng lại leftAt, bổ sung GroupEvent, kho mock và SQL; giữ lịch sử khi tham gia lại, receipt theo từng người nhận. Chỉnh giao diện theo phản hồi của Trang: nền trắng, icon, menu, chọn Admin, thông báo hệ thống và bố cục co theo cửa sổ; điều chỉnh khung chat U09 dùng chung. | Trang chạy ứng dụng và cung cấp phản hồi; AI đối chiếu mã với SVG/PNG, rà soát diff và git diff --check. AI chưa build/chạy/test hoặc thực thi SQL. Các thao tác U10/U12 và xã hội chưa tích hợp được vô hiệu hóa rõ ràng. | `main` |
| 6 | `18/11/2026 20:53 (UTC+7)` | Codex (GPT-6.1-sol) | Hoàn thiện giao diện U10 theo Figma | "Chỉnh giao diện U10 theo frame Figma: Dùng MessageSearchDeletePanel và cách bố trí hiện có làm điểm bắt đầu; điều chỉnh cách đặt panel nếu cần để khớp Figma. Chỉ dựng và sắp xếp thành phần giao diện; không triển khai tìm kiếm, lọc, xóa, thu hồi, cuộn tới tin hoặc cập nhật dữ liệu." | Đối chiếu SVG/PNG U10; chỉnh MessageSearchDeletePanel thành panel bên phải khung chat, bổ sung giao diện bộ lọc người gửi/ngày, lịch, danh sách kết quả, trạng thái chọn tin và các hộp xác nhận. Điều chỉnh ChatPanel để đặt U10 và hiển thị trạng thái chọn; thêm 6 icon SVG. Các hàng kết quả dùng câu chữ cố định từ frame, không truy vấn dữ liệu. | AI rà soát mã, tài nguyên và git diff --check, không có lỗi whitespace. Chỉ thay đổi 2 file GUI và 6 icon; giữ nguyên nghiệp vụ, BUS/DAO, model, mock, SQL và seeder. Chưa build/chạy/test; Trang đã so sánh thủ công với Figma. | `main` |
| 7 | `18/11/2026 21:46 (UTC+7)` | Codex (GPT-6.1-sol) | Thiết kế giao diện gợi ý AI và báo spam U12 theo Figma | "Chỉ chỉnh bố cục và trình bày LlmAssistDialog, ReportSpamDialog theo SVG/PNG U12; giữ nguyên hành vi, không bổ sung nghiệp vụ hoặc xử lý dữ liệu." | Dựng lựa chọn văn phong, vùng nội dung, các mẫu trạng thái gợi ý và hàng nút AI; dựng thông tin người bị báo cáo, tin đính kèm, ô lý do, mẫu lỗi và xác nhận báo spam. Thêm U12View dùng riêng và 5 icon SVG. Các trạng thái được cấu hình bằng Presentation; không thêm validation, gọi BUS, tạo gợi ý/báo cáo, thay bản nháp, gửi tin hoặc block tài khoản. | AI đã đối chiếu mã với SVG/PNG, rà icon và git diff --check; chưa build/chạy/test, chưa nối dữ liệu thật. Trang đã so sánh thủ công với Figma. | `main` |
| 8 | `18/11/2026 22:27 (UTC+7)` | Codex (GPT-6.1-sol) | Chỉnh giao diện A03 theo Figma và phong cách Admin của Thành | "Chỉ chỉnh GroupListPanel theo frame A03; tái sử dụng thành phần Admin hiện có, giữ nguyên hành vi; không sửa AdminFrame, A04–A09 hoặc bổ sung nghiệp vụ/dữ liệu." | Thay placeholder bằng bố cục danh sách nhóm, trạng thái rỗng và chi tiết Thành viên/Admin. Tái sử dụng AdminUi cho màu, font, card, nút, ô nhập, combo, tab, avatar và bảng. Nội dung và số đếm trình bày lấy từ frame; không nối BUS/DAO, lọc, sắp xếp hoặc tính dữ liệu mới. | Chỉ sửa GroupListPanel.java; giữ nguyên các thay đổi trước đó. AI đối chiếu mã với SVG/PNG và rà diff; git diff --check không có lỗi. Chưa build/chạy/test; Trang đã so sánh thủ công với Figma. | `main` |
| 9 | | | | | | | |

---

## PHẦN 3: NHẬT KÝ CỦA TẤN THÀNH ([TV3])
* **Họ và tên:** Thành (nhóm trưởng)  
* **MSSV:** ...  
* **Phạm vi phụ trách:** Nghiệp vụ LLM & báo spam phía user (USR-03.12, USR-05.01), Báo cáo Spam (A04), Thống kê JFreeChart (A05-A09), ghép SQL & dữ liệu mẫu, đóng gói.

| STT | Thời gian | Công cụ AI | Mục đích / Yêu cầu | Prompt chính | Nội dung AI hỗ trợ | Đánh giá & Chỉnh sửa của Sinh viên | Commit / Nhánh |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| *Mẫu* | `12/11/2026` | *Gemini 1.5 Pro* | *Vẽ biểu đồ đăng ký mới A06* | *"Sử dụng JFreeChart tạo TimeSeriesChart hiển thị lượng user đăng ký theo ngày"* | *Sinh mã tích hợp ChartFactory.createTimeSeriesChart và gán theme FlatLaf* | *Đổi màu đường biểu đồ cho trùng theme PRIMARY, thêm dữ liệu MockDataSeeder* | `tv3/feat-stats-jfreechart` |
| 1 | `11/11/2026` | Claude (claude-opus-5-5) | Đồng bộ repo với bảng phân công điều chỉnh | "Đọc repo, đối chiếu PhanCong và Requirement Analysis, sửa các chỗ lệch," | Thêm `MessageStatus`, trường thu hồi/trạng thái cho `Message`, `cleared_before`; bỏ `DISMISSED`; khung `SpamReportBUS/DAO`, `LlmAssistBUS`; sửa SQL 00-03, 90 (BCrypt, ràng buộc); cập nhật tài liệu, `KE_HOACH_V1.md` | *đã kiểm tra các file có bị thiếu sót hoặc thêm bớt hay không)* | chưa commit |
| 2 | `12/11/2026 22:15 (UTC+7)` | Antigravity (Gemini) | Bổ sung 3 kịch bản seed test còn thiếu của TV2 & đồng bộ `MockDataSeeder` với `90_seed.sql` | "Bổ sung 3 mục còn thiếu. Sau đó để tôi tự test" | Thêm xóa tin nhắn phía tôi (`MessageDeletion`) & `clearedBefore` cho thành viên; thêm từ khóa "deadline đồ án" & nhóm chat trống; gán đúng 3 Admin cho nhóm đồ án (BR-04.05); tạo tin spam thật gắn SpamReport; đồng bộ hoàn toàn với `script/90_seed.sql`. | Đã chạy `mvnw test` đạt `BUILD SUCCESS` (4/4 tests passed), dọn dẹp `mvnw clean`, chuẩn bị các bước manual test chi tiết. | Commit `ab03732` |
| 3 | `17/11/2026 14:10 (UTC+7)` | Antigravity (Gemini) | Thiết kế và hoàn thiện màn hình Quản lý Báo cáo Spam (A04) theo bản mẫu Figma | "đây là UI đã design và chốt cho project." | Code Java Swing hoàn chỉnh cho `SpamReportPanel.java` (bộ lọc người dùng, từ/đến ngày, sắp xếp, 3 pills trạng thái, bảng dữ liệu, badge màu), tạo `SpamDetailDialog.java` (xem tin nhắn vi phạm, khóa user, bỏ qua), hoàn thiện `SpamBUS`/`SpamDAO`, bổ sung unit test. | Build thành công 100% (5/5 tests passed), kiểm tra giao diện khớp 1:1 với Figma. | Nhánh `main` |
| 4 | `17/11/2026 22:30 (UTC+7)` | Claude (claude-fable-5-2) | Hoàn thiện toàn bộ A04-A09 theo Figma, đồng bộ dữ liệu mẫu và SQL | "Tôi đã cung cấp file cho bạn trong đó gồm giao diện của màn hình từ A04-A09; hãy lập trình hoàn chỉnh , BUS/DAO, MockDataSeeder; Lưu ý chỉ sửa file của TV3" | Viết lại `SpamReportPanel`, thêm `SpamDetailPanel` (trang chi tiết) và `SpamDetailDialog` (xác nhận khóa/bỏ qua, xem tài khoản); viết `NewRegistrationPanel`, `RegistrationChartPanel`, `FriendStatsPanel`, `ActivityStatsPanel`, `ActivityChartPanel`, lớp nền `MonthlyChartPanel` và bộ giao diện `AdminUi`; viết lại `SpamBUS/SpamDAO`, `StatisticsBUS/StatisticsDAO`; sửa mốc thời gian báo cáo spam, thêm 5 user đăng ký 11/2026, bỏ sự kiện mở app ở tương lai; đồng bộ `90_seed.sql`; thêm `SpamBusTest`, `StatisticsBusTest`, `SpamReportBusTest`. | Đã chạy `mvnw test` đạt `BUILD SUCCESS` 19/19 tests; mở `AdminApp` kiểm tra toàn bộ 6 màn hình khớp giao diện Figma; gỡ bỏ các ký tự emoji trên `AdminFrame` tránh lỗi ô vuông; cập nhật `README.md` lệnh chạy chuẩn. | Nhánh `main` |
| 5 | `17/11/2026 23:20 (UTC+7)` | Antigravity (Gemini) | Tinh chỉnh và đồng bộ 100% khung sườn AdminFrame theo thiết kế Figma ChatMe Quản trị | "Hãy giúp tôi hoàn thiện phần UI cho giống nhất. Thay đổi toàn bộ ở phía admin" | Tái thiết kế toàn diện `AdminFrame.java`: gỡ bỏ hoàn toàn header xanh dương, chuyển sidebar sang màu cam đào (`#EDB48C`), vẽ logo ChatMe, 9 menu phẳng với icon vector và thẻ trắng bo góc active, card Quản trị viên `@admin` và nút Đăng xuất dạng pill; tự động chọn sẵn màn hình A04; đảm bảo 19/19 tests qua. | Đã chạy `mvnw.cmd -pl admin compile exec:java` kiểm tra trực quan, toàn bộ cửa sổ Admin biến hình chuẩn 100% theo bản mẫu Figma, các chuyển đổi menu mượt mà, không còn lỗi ô vuông font chữ. | Nhánh `main` |
| 6 | | | | | | | |

