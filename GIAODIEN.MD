Đặc tả thiết kế giao diện NexoCloud
Phong cách Personal Cloud Library
1. Định hướng mỹ thuật
Thiết kế theo phong cách Premium Light, Visual-first. Giao diện cần tạo cảm giác đây là một thư viện tài sản số cá nhân được chăm chút, hiện đại và cao cấp, không giống giao diện Telegram và cũng không giống trình quản lý tệp Android mặc định.
Nền chính: #F6F7FA, sáng nhẹ, tránh trắng gắt.
Bề mặt: #FFFFFF.
Màu nhấn: #2689D8.
Nền nhấn nhẹ: #E8F3FC.
Chữ chính: #18212F.
Chữ phụ: #87909E.
Đường phân cách: #EDF0F4.
Bóng: rất nhẹ, chỉ dùng để tách lớp khi cần; không biến mọi khu vực thành card nổi.
Bo góc: nhất quán, mềm vừa phải. Card lớn khoảng 20–24dp; thành phần nhỏ khoảng 12–16dp.
Khoảng trắng: rộng rãi, có nhịp điệu. Không nhồi quá nhiều thông tin vào một viewport.
Dùng font sans-serif hiện đại, dễ đọc. Tiêu đề màn hình có trọng lượng rõ; tên tệp ưu tiên độ dễ đọc hơn kiểu chữ trang trí. Số liệu phụ, ngày tháng và metadata dùng cỡ nhỏ hơn, màu dịu hơn.
2. Khung giao diện dùng chung
Nội dung nằm trên nền xám rất nhạt #F6F7FA.
Các vùng nội dung chính đặt trên nền trắng hoặc nền trong suốt tùy cấp độ phân cấp. Chỉ dùng card khi cần gom nhóm trực quan.
Lề ngang màn hình nhất quán, khoảng 20dp.
Khoảng cách giữa các nhóm nội dung lớn khoảng 24–28dp; giữa tiêu đề và nội dung khoảng 12–16dp.
Icon nét đơn giản, cùng một hệ nét và kích thước. Không trộn icon filled, outline và emoji.
Thanh điều hướng dưới cùng có nền trắng, nằm cố định, có đường phân cách mảnh ở cạnh trên. Bốn mục: Home, Files, Transfers, Settings. Mục đang chọn dùng màu xanh và nền nhấn nhẹ dạng viên bo tròn; mục chưa chọn dùng màu xám.
Nội dung phải tôn trọng vùng system bars và không bị thanh điều hướng che khuất.
3. Màn hình Home
Bố cục tổng thể
Màn hình có cảm giác như một dashboard thư viện cá nhân, thoáng và có điểm nhấn thị giác. Nội dung cuộn dọc.
Vùng đầu trang
Phía trên cùng là lời chào ngắn ở bên trái, cỡ chữ vừa, màu phụ.
Ngay dưới là tiêu đề lớn My Cloud, đậm, màu chữ chính.
Bên phải tiêu đề là avatar tài khoản dạng hình tròn. Nút tìm kiếm là icon riêng, đặt cạnh avatar hoặc trong cùng hàng tùy chiều rộng.
Header không nằm trong card, để nền thoáng.
Thẻ tổng quan dung lượng
Một khối ngang lớn, nền xanh dương đậm hoặc gradient xanh rất tiết chế, bo góc lớn.
Bên trái hiển thị nhãn nhỏ “Cloud storage” và con số dung lượng đã sử dụng với cỡ chữ lớn, tương phản cao.
Bên dưới là thanh biểu thị dung lượng dạng capsule, nền thanh mờ và phần đã dùng màu trắng hoặc xanh sáng.
Thông tin phụ nằm ở hàng cuối, nhỏ và ít tương phản hơn.
Không dùng biểu đồ tròn lớn hoặc nhiều con số cạnh tranh với số liệu chính.
Khu vực truy cập nhanh
Tiêu đề “Browse by type” ở bên trái; liên kết “See all” nhỏ ở bên phải.
Các loại tệp hiển thị thành một hàng ngang có thể cuộn.
Mỗi mục là một ô vuông bo góc lớn, nền pastel riêng biệt rất nhạt; icon đại diện đặt giữa, nhãn nằm bên dưới.
Các ô có kích thước đồng đều, không dùng card có viền đậm.
Khu vực tệp gần đây
Tiêu đề “Recent files” cùng liên kết “See all”.
Hiển thị dạng lưới 2 cột. Thumbnail là phần nổi bật nhất của mỗi item, tỷ lệ ảnh gần vuông hoặc 4:3, bo góc 14–16dp.
Ảnh hiển thị trực tiếp; video có biểu tượng play nhỏ ở góc; tài liệu có thumbnail xem trước hoặc biểu tượng định dạng trên nền màu nhẹ.
Tên tệp nằm ngay dưới thumbnail, tối đa hai dòng. Dòng metadata nhỏ hơn, màu xám.
Không đặt toàn bộ item vào một card riêng có bóng.
Khu vực hoạt động gần đây
Nằm dưới lưới tệp, trình bày dạng danh sách gọn.
Mỗi dòng có icon hoặc thumbnail nhỏ bên trái, nội dung chính ở giữa, thời gian ở mép phải.
Đường phân cách mảnh, không tạo các khối card riêng.
4. Màn hình Files
Đây là màn hình trọng tâm về mặt thị giác. Cần tạo cảm giác đang duyệt một thư viện được tổ chức tốt, trong đó thumbnail và folder có vai trò chính.
Header
Tiêu đề vị trí hiện tại ở góc trái, cỡ lớn và đậm.
Nếu đang ở thư mục con, breadcrumb hiển thị bên dưới tiêu đề bằng chữ nhỏ hơn, màu phụ.
Nút tìm kiếm và nút đổi kiểu hiển thị đặt ở phía phải.
Không đặt header trong một card.
Thanh công cụ lọc và sắp xếp
Nằm ngay dưới header.
Các lựa chọn lọc hiển thị dưới dạng chip bo tròn. Chip đang chọn có nền xanh nhạt và chữ xanh; chip còn lại có nền trắng hoặc trong suốt, viền rất nhẹ.
Nút sort và các tùy chọn phụ dùng icon nhỏ, không chiếm nhiều diện tích.
Có khoảng cách đủ rõ giữa thanh chip và nội dung thư viện.
Khu vực folder
Các thư mục được đặt ở phần đầu danh sách.
Grid 2 cột. Mỗi folder là một khối ngang bo góc 16dp, nền trắng, không có bóng đậm.
Icon folder lớn ở bên trái; tên folder và số lượng mục nằm bên phải.
Màu icon folder có thể khác nhau nhẹ theo nhóm, nhưng phải nằm trong bảng màu pastel thống nhất.
Các folder có cùng chiều cao và căn lề thẳng hàng.
Khu vực file
Tiêu đề nhóm nhỏ như “Files” hoặc “Recent” phân tách folder với tệp.
Mặc định dùng grid 2 cột, thumbnail lớn.
Ảnh và video dùng thumbnail thật, không thay bằng icon file chung chung.
Tệp PDF có vùng preview trang đầu; tài liệu không có preview dùng biểu tượng định dạng lớn trên nền pastel.
Tên tệp tối đa hai dòng, metadata nằm dưới tên với cỡ nhỏ.
Các item cùng kích thước, khoảng cách ngang/dọc đồng nhất.
Khi chuyển sang list view, mỗi hàng có thumbnail vuông nhỏ ở trái, tên và metadata ở giữa, menu ở phải. Chiều cao hàng vừa đủ thoáng, không quá dày đặc.
Trạng thái chọn nhiều
Header chuyển thành thanh chọn với số lượng mục đang chọn.
Các item được đánh dấu bằng vòng chọn rõ ràng ở góc thumbnail.
Thanh thao tác xuất hiện ở cạnh dưới vùng nội dung, có nền trắng và bóng nhẹ; icon cùng nhãn ngắn, không che nội dung quá nhiều.
5. Màn hình File Preview
Màn hình xem trước cần ưu tiên nội dung tệp, giảm tối đa yếu tố trang trí.
Thanh trên cùng
Nút quay lại ở bên trái.
Tên tệp nằm ở giữa hoặc bên trái sau nút back, hiển thị tối đa hai dòng nếu cần.
Nút menu phụ ở bên phải.
Nền trắng, đường phân cách dưới rất mảnh.
Vùng xem trước
Chiếm phần lớn diện tích phía trên.
Với ảnh: ảnh nằm giữa vùng nền xám rất nhạt, giữ đúng tỷ lệ, không bị cắt; cho phép phóng to và thu nhỏ.
Với video: khung phát có tỷ lệ phù hợp, nền tối trong vùng player; nút play ở trung tâm, thanh tiến trình và thời lượng đặt phía dưới.
Với PDF: trang giấy trắng nằm trên nền xám nhạt, có bóng cực nhẹ để phân biệt mặt giấy; giữ lề trang rõ ràng.
Với loại tệp không xem trước được: biểu tượng định dạng lớn ở trung tâm, tên tệp và dung lượng đặt bên dưới.
Bảng thông tin
Nằm phía dưới vùng preview.
Tên tệp là dòng nổi bật nhất.
Metadata như loại tệp, dung lượng và ngày tải lên hiển thị thành các dòng ngắn, có nhãn phụ màu xám.
Có thể dùng một bề mặt trắng bo góc lớn để gom nhóm thông tin, nhưng không dùng quá nhiều đường viền.
Thanh hành động
Nút Download là hành động chính, dùng màu xanh, kích thước nổi bật.
Share và các thao tác phụ dùng icon hoặc nút nền nhạt.
Các nút được bố trí cân đối, không để thanh hành động lấn át nội dung xem trước.
6. Màn hình Transfers
Màn hình này thiên về trạng thái và tiến trình, nhưng vẫn giữ ngôn ngữ thị giác nhẹ nhàng của toàn ứng dụng.
Header
Tiêu đề “Transfers” cỡ lớn, đậm.
Không cần banner hoặc thẻ tổng quan lớn.
Bộ lọc trạng thái
Các tab/chip: All, Uploading, Downloading, Completed, Failed.
Tab đang chọn có nền xanh nhạt hoặc gạch nhấn màu xanh.
Các tab nằm trên một hàng ngang; nếu không đủ chỗ thì cuộn ngang, không thu nhỏ chữ quá mức.
Danh sách tác vụ
Mỗi tác vụ là một hàng hoặc card phẳng trên nền trắng.
Thumbnail/icon tệp nằm bên trái, kích thước khoảng 48–56dp.
Tên tệp và loại tác vụ nằm ở giữa; trạng thái phụ và dung lượng nằm bên dưới.
Phần trăm và tốc độ có thể đặt ở mép phải hoặc dưới tên, tùy độ dài.
Progress bar mảnh, bo tròn, màu xanh; trạng thái lỗi dùng màu đỏ tiết chế.
Các tác vụ cách nhau bằng khoảng trắng hoặc divider mảnh, không đóng khung từng dòng bằng viền đậm.
Nút điều khiển như pause, resume hoặc retry dùng icon nhất quán ở cạnh phải.
Trạng thái rỗng
Minh họa line-art đơn giản ở giữa vùng nội dung.
Một tiêu đề ngắn và mô tả nhỏ bên dưới.
Không dùng hình minh họa nhiều màu hoặc chiếm gần hết màn hình.
7. Màn hình Settings
Settings cần gọn, có thứ bậc rõ ràng và không mang cảm giác bảng điều khiển kỹ thuật.
Header
Tiêu đề “Settings” lớn, đậm, căn trái.
Nền sáng, không có banner.
Thẻ tài khoản
Một hàng tài khoản nổi bật ở đầu trang.
Avatar tròn bên trái.
Tên tài khoản và trạng thái kết nối ở giữa.
Chevron ở mép phải.
Bề mặt trắng, bo góc lớn, bóng rất nhẹ hoặc không bóng.
Các nhóm cài đặt
Chia thành nhóm có tiêu đề nhỏ, chữ in vừa phải và màu phụ.
Mỗi lựa chọn là một hàng nền trắng hoặc nền trong suốt.
Icon nằm trong ô nền pastel nhỏ ở bên trái.
Tên mục ở giữa, mô tả phụ nếu cần.
Giá trị hiện tại hoặc chevron nằm bên phải.
Chiều cao hàng đồng nhất, vùng chạm rộng.
Các nhóm cách nhau bằng khoảng trắng lớn hơn khoảng cách giữa các hàng.
Không biến mỗi mục cài đặt thành một card riêng.
Phần cuối
Phiên bản ứng dụng và thông tin phụ dùng chữ nhỏ, màu xám, căn giữa.
Giữ khoảng trống đủ rộng phía trên thanh điều hướng.
8. Quy chuẩn component
Button chính: nền xanh #2689D8, chữ trắng, bo góc 14–16dp, chiều cao khoảng 48–52dp.
Button phụ: nền #E8F3FC, chữ xanh; tránh viền xanh đậm.
Chip: capsule, chiều cao khoảng 32–36dp, chữ vừa đủ đọc.
Search field: nền trắng, bo góc 14–16dp, icon tìm kiếm bên trái, placeholder màu xám.
Thumbnail: bo góc 14–16dp; không dùng viền nếu không cần.
Avatar: hình tròn, kích thước nhất quán.
Divider: #EDF0F4, mảnh và chỉ dùng để phân tách khi khoảng trắng chưa đủ.
Icon: một phong cách outline đồng nhất, nét vừa, tránh icon quá nhỏ.
Loading: skeleton có hình dạng tương ứng nội dung thật; không dùng spinner lớn làm trạng thái tải mặc định.
Empty state: minh họa đơn giản, tiêu đề ngắn, mô tả một dòng hoặc hai dòng.
9. Chuyển động và phản hồi thị giác
Chuyển màn hình nhẹ, nhanh, không dùng hiệu ứng phô trương.
Khi mở thư mục, nội dung thay đổi mượt và giữ cảm giác liên tục.
Khi mở preview, vùng nội dung có thể chuyển tiếp từ thumbnail tương ứng.
Press state dùng thay đổi nền nhẹ hoặc giảm opacity; không phóng to nút quá mức.
Skeleton chuyển sang nội dung thật không gây nhấp nháy bố cục.
Progress bar cập nhật mượt, không giật.
Bottom navigation giữ vị trí ổn định khi chuyển giữa bốn mục chính.
10. Những điều cần tránh
Không thiết kế như Telegram clone.
Không dùng giao diện file manager Android kiểu cũ với danh sách icon đơn điệu.
Không biến mọi thành phần thành card nổi có bóng.
Không lạm dụng gradient, glassmorphism, blur hoặc hiệu ứng phát sáng.
Không dùng quá nhiều màu phân loại cạnh tranh nhau.
Không để metadata nhỏ đến mức khó đọc.
Không dùng thumbnail giả khi có thể hiển thị preview thực.
Không nhồi quá nhiều nút và thông tin vào cùng một hàng.
Không để mỗi màn hình có một kiểu bo góc, icon hoặc khoảng cách khác nhau.
11. Tiêu chí đánh giá bản dựng giao diện
Nhìn tổng thể phải nhận ra ngay phong cách Premium Light, sáng, thoáng và thiên về hình ảnh.
Home có phân cấp rõ giữa tổng quan dung lượng, nhóm loại tệp và thư viện gần đây.
Files phải làm nổi bật thumbnail và folder, không biến thành danh sách chức năng.
Preview phải dành phần lớn diện tích cho nội dung tệp.
Transfers phải giúp nhận biết tiến trình chỉ bằng một lượt nhìn.
Settings phải gọn, có nhóm rõ và không mang cảm giác màn hình kỹ thuật.
Bốn tab điều hướng, typography, màu sắc, icon, bo góc và khoảng cách phải nhất quán trên toàn ứng dụng.

Đặc tả phương pháp sử dụng Telegram làm Cloud Storage và cơ chế hoạt động của Client
1. Mục tiêu và mô hình tổng thể
Ứng dụng Android sử dụng tài khoản Telegram cá nhân làm backend lưu trữ file. Telegram giữ các file gốc dưới dạng media đính kèm trong tin nhắn. Ứng dụng Android đóng vai trò client quản lý thư viện: lập chỉ mục, tổ chức thư mục ảo, tìm kiếm, preview, upload và download.
Mô hình này có thể gọi là Client-side Virtual File System / Personal Cloud Library.
Phân chia trách nhiệm:
Thành phần                          Trách nhiệm
Telegram                            Lưu tin nhắn và media gốc
Android Client                      Quản lý thư viện, metadata, thư mục ảo, tìm kiếm và giao diện
Room Database                       Lưu chỉ mục file và cấu trúc thư viện phía client
Local Cache                         Lưu thumbnail, metadata và dữ liệu tạm phục vụ trải nghiệm
Transfer Manager                    Điều phối upload/download và trạng thái tác vụ
Telegram không cần hiểu khái niệm thư mục, favorite hoặc tag của ứng dụng. Những khái niệm này được quản lý ở phía client.
2. Kết nối Telegram
2.1. Giao thức
Ứng dụng cần truy cập Telegram bằng giao thức dành cho client, tức MTProto thông qua tài khoản Telegram cá nhân.
Không sử dụng Telegram Bot API làm cơ chế chính cho mô hình này, vì mục tiêu là thao tác với dữ liệu thuộc tài khoản người dùng, bao gồm khu vực lưu trữ riêng tư của tài khoản.
TDLib là một phương án triển khai client MTProto. Tự triển khai MTProto là một phương án khác. Chưa có quyết định cuối cùng giữa hai phương án; cần đánh giá khả năng tương thích Android, độ ổn định, quản lý session, upload/download và chi phí bảo trì trước khi chọn.
2.2. API ID và API Hash
API ID và API Hash được cấu hình trong GitHub Secrets.
GitHub Actions đọc Secrets khi build và truyền giá trị vào cấu hình Gradle theo cách phù hợp.
Không ghi trực tiếp hai giá trị này vào source code.
Không đưa Telegram session của người dùng vào APK hoặc dùng chung session giữa các bản cài đặt.
2.3. Phiên đăng nhập
Session Telegram thuộc về tài khoản người dùng và phải được quản lý riêng trên thiết bị sau khi đăng nhập thành công.
Yêu cầu: - Hỗ trợ trạng thái chưa đăng nhập, đang đăng nhập, đã kết nối và mất kết nối. - Session phải được lưu trữ an toàn theo khả năng nền tảng và thư viện được chọn. - Có quy trình đăng xuất để xóa thông tin session cục bộ. - Không ghi session hoặc thông tin xác thực nhạy cảm vào log. - Không đồng bộ session lên backend riêng của ứng dụng.
3. Nơi lưu file trên Telegram
Có hai phương án đang được cân nhắc:
Saved Messages của tài khoản người dùng.
Private Channel do người dùng quản lý.
Chưa chốt phương án nào. Lớp lưu trữ cần được thiết kế để có thể cấu hình peer lưu trữ, thay vì rải ID của một cuộc trò chuyện cụ thể khắp mã nguồn.
Về mặt xử lý, ứng dụng cần xác định chính xác peer được dùng làm kho file. Mỗi file được lưu trong một message thuộc peer đó.
Không coi Telegram là hệ thống thư mục của ứng dụng. Cấu trúc thư mục và phân loại được tạo ở client.
4. Định danh file
Đây là phần quan trọng để bảo đảm file luôn được tham chiếu chính xác.
4.1. Client File ID
clientFileId là ID riêng do ứng dụng tạo, nên dùng UUID.
Đặc tính: - Duy nhất trong phạm vi dữ liệu ứng dụng. - Không đổi khi đổi tên file. - Không đổi khi di chuyển file giữa các thư mục. - Không đổi khi thay đổi favorite hoặc tags. - Là khóa định danh chính của file trong thư viện client.
4.2. Telegram Message ID
Một file gốc được tham chiếu thông qua: - telegramPeerId - telegramMessageId
Phải dùng cả hai giá trị vì message ID chỉ có ý nghĩa trong phạm vi peer/conversation tương ứng, không phải định danh toàn cục cho mọi cuộc trò chuyện.
4.3. Quan hệ định danh
Một bản ghi thư viện liên kết Client File ID với message Telegram chứa media gốc:
clientFileId -> telegramPeerId + telegramMessageId -> media gốc
Không dùng các yếu tố sau làm định danh thay thế: - Tên file. - Vị trí của file trong danh sách. - Thứ tự message được quét. - Chỉ riêng Telegram File ID.
Có thể có nhiều file trùng tên. Cặp peer ID và message ID giúp client truy xuất đúng message nguồn.
5. Cấu trúc dữ liệu phía client
5.1. File record
Mỗi file cần có tối thiểu các trường:
Trường                Ý nghĩa
clientFileId        ID UUID do ứng dụng tạo telegramPeerId      Peer chứa message gốc telegramMessageId   ID message chứa media fileName            Tên hiển thị trong thư viện mimeType            MIME type nếu xác định được fileSize            Kích thước file nếu xác định được folderId            Thư mục ảo chứa file
Có thể bổ sung metadata khi cần: - Favorite. - Tags. - Upload date. - Thumbnail/cache reference. - Trạng thái liên kết với message gốc. - Metadata media như thời lượng hoặc kích thước ảnh nếu có.
Không được coi metadata tùy chọn là dữ liệu luôn có sẵn. Cần xử lý trường hợp Telegram không trả về hoặc không xác định được một giá trị.
5.2. Folder record
Trường                              Ý nghĩa
folderId                          ID thư mục do client tạo
folderName                        Tên thư mục
parentFolderId                    ID thư mục cha; giá trị rỗng/null biểu thị thư mục gốc
Thư mục là cấu trúc ảo trong Room, không phải thư mục thật trên Telegram.
5.3. Quy tắc thay đổi metadata
Rename: cập nhật tên hiển thị phía client, giữ nguyên clientFileId và liên kết Telegram.
Move: cập nhật folderId, giữ nguyên định danh file và liên kết Telegram.
Favorite: cập nhật metadata phía client.
Tags: cập nhật metadata phía client.
Các thao tác trên không được vô tình tạo một message Telegram mới hoặc làm thay đổi liên kết đến media gốc.
Việc đổi tên hiển thị trong ứng dụng không đồng nghĩa với đổi tên file gốc đã gửi trên Telegram.
6. Luồng upload
Luồng logic:
Người dùng chọn file trên thiết bị.
Client đọc metadata cần thiết như tên, MIME type và kích thước.
Transfer Manager tạo tác vụ upload và hiển thị trạng thái.
Client gửi file lên peer lưu trữ Telegram đã cấu hình.
Telegram tạo message chứa media.
Client nhận thông tin peer và message của message vừa tạo.
Client tạo clientFileId mới.
Client lưu file record vào Room, liên kết Client File ID với cặp telegramPeerId và telegramMessageId.
UI cập nhật thư viện và trạng thái tác vụ.
Điều kiện quan trọng: - Chỉ coi upload hoàn tất khi client có đủ thông tin để tham chiếu message chứa media. - Nếu upload thành công trên Telegram nhưng việc ghi Room thất bại, cần có khả năng đối soát để tránh file đã nằm trên Telegram nhưng không xuất hiện trong thư viện. - Không tạo file record hoàn chỉnh với liên kết Telegram giả hoặc chưa xác minh. - Upload phải chạy nền phù hợp và không chặn UI.
7. Luồng đồng bộ và lập chỉ mục
7.1. Lần kết nối/khởi tạo đầu tiên
Khi chưa có chỉ mục cục bộ hoặc cần khôi phục: 1. Kết nối Telegram. 2. Xác định peer lưu trữ. 3. Đọc lịch sử message trong peer. 4. Phát hiện message có media thuộc phạm vi file ứng dụng hỗ trợ. 5. Đọc metadata media có thể lấy được. 6. Tạo hoặc cập nhật file record trong Room. 7. Hiển thị thư viện từ dữ liệu Room.
Khi quét lịch sử, phải lưu liên kết message nguồn bằng telegramPeerId và telegramMessageId.
7.2. Những lần mở ứng dụng tiếp theo
Không quét toàn bộ lịch sử Telegram mỗi lần mở ứng dụng.
Thứ tự ưu tiên: 1. Đọc Room để hiển thị thư viện nhanh. 2. Chạy đồng bộ nền. 3. Lấy các message mới kể từ mốc đồng bộ gần nhất theo khả năng API/thư viện. 4. Cập nhật metadata hoặc trạng thái liên kết khi phát hiện thay đổi. 5. Lưu mốc đồng bộ mới sau khi xử lý thành công.
Cần thiết kế cơ chế phân trang và lưu tiến độ đồng bộ. Không giả định mọi thay đổi trong lịch sử đều có thể phát hiện chỉ bằng một mốc đơn giản nếu API/thư viện được chọn không bảo đảm điều đó.
7.3. Đối soát
Cần có cách kiểm tra những record trong Room có còn trỏ đến message/media hợp lệ hay không.
Nếu message gốc đã bị xóa hoặc không còn truy cập: - Đánh dấu record mất liên kết hoặc không khả dụng. - Hiển thị trạng thái phù hợp trong UI. - Không giả lập rằng file vẫn có thể tải xuống. - Không tự xóa record hoặc message khác khi chưa có quy tắc sản phẩm được phê duyệt.
8. Luồng preview và download chính xác file gốc
Khi người dùng chọn Download hoặc Preview:
UI cung cấp clientFileId.
Client truy vấn Room bằng clientFileId.
Room trả về telegramPeerId và telegramMessageId.
Telegram client truy xuất đúng message trong đúng peer.
Client xác minh message có media tương ứng.
Client lấy media/file location từ message đó.
Client tải đúng media gốc.
Transfer Manager cập nhật tiến độ và trạng thái.
Khi hoàn tất, client cung cấp file cho preview hoặc lưu vào vị trí tải xuống đã cấu hình.
Điểm bắt buộc: - Không tìm file bằng tên. - Không lấy file theo thứ tự trong danh sách. - Không chỉ dùng Telegram File ID để suy ra message nguồn. - Không tải một file khác chỉ vì trùng tên hoặc trùng một phần metadata. - Nếu không truy xuất được đúng message hoặc media, phải báo lỗi thay vì tải một kết quả gần giống.
Mục tiêu là bảo đảm Client File ID luôn dẫn đến đúng message Telegram gốc, rồi từ message đó mới lấy media để tải.
9. Xóa và mất liên kết
Hành vi xóa cần được phân biệt rõ:
Xóa khỏi thư viện client: xóa hoặc ẩn record phía Room theo quy tắc sản phẩm; không mặc định xóa message Telegram.
Xóa message/file trên Telegram: thao tác tác động đến dữ liệu gốc trên Telegram và cần được xác nhận rõ trong thiết kế sản phẩm.
Chưa có quyết định cuối cùng về việc nút Delete sẽ chỉ xóa khỏi thư viện hay xóa cả message gốc. Không tự gộp hai hành vi thành một.
Khi message gốc bị xóa từ Telegram: - Record client phải được đánh dấu không còn liên kết hợp lệ khi phát hiện. - Preview/download phải kiểm tra lại nguồn và báo lỗi phù hợp. - Metadata cục bộ có thể được giữ lại để người dùng nhận biết file đã mất nguồn, tùy chính sách sản phẩm sau này.
10. Offline và cache
Khi không có mạng: - Room vẫn cung cấp danh sách file và metadata đã lập chỉ mục. - Thumbnail đã cache vẫn có thể hiển thị. - Nội dung file chỉ xem được offline nếu bản nội dung đó đã được cache/tải về và còn tồn tại trên thiết bị. - Upload, đồng bộ và download mới cần kết nối phải được đưa vào trạng thái chờ hoặc báo không khả dụng.
Cache cần có cơ chế quản lý dung lượng và dọn dẹp. Không được xóa file người dùng đã tải xuống như thể đó chỉ là cache nếu chưa phân biệt rõ hai loại dữ liệu.
11. Transfer Manager
Transfer Manager quản lý tập trung upload và download.
Thông tin tác vụ nên có: - ID tác vụ nội bộ. - Loại tác vụ: upload/download. - Client File ID nếu file đã có record. - Trạng thái. - Tiến độ. - Tốc độ nếu có. - Dung lượng đã truyền và tổng dung lượng nếu xác định được. - Thông tin lỗi nếu thất bại.
Trạng thái tối thiểu: - Queued. - Running. - Paused. - Completed. - Failed. - Cancelled.
Cần giới hạn số tác vụ đồng thời hợp lý. Việc pause/resume phụ thuộc khả năng hỗ trợ thực tế của thư viện Telegram và quy trình truyền file; không hiển thị nút có vẻ hoạt động nếu backend không hỗ trợ hành vi đó.
12. Khôi phục dữ liệu khi cài lại ứng dụng
Sau khi cài lại hoặc xóa dữ liệu ứng dụng: - Room cũ có thể không còn. - Client có thể đăng nhập lại Telegram và quét lịch sử peer lưu trữ để dựng lại danh sách file. - Các file gốc vẫn có thể được phát hiện nếu message còn tồn tại và tài khoản còn quyền truy cập.
Tuy nhiên, những metadata chỉ tồn tại ở client như: - Cây thư mục. - Tên hiển thị đã đổi riêng trong ứng dụng. - Favorite. - Tags. - Các phân loại tùy chỉnh.
sẽ không tự khôi phục chỉ bằng cách quét message Telegram. Muốn khôi phục các dữ liệu này cần một cơ chế backup/sync metadata riêng. Cơ chế đó chưa được chốt trong phạm vi tài liệu này.
13. Các nguyên tắc kỹ thuật bắt buộc
Telegram là nơi lưu file gốc; client là nơi quản lý thư viện và metadata.
Mỗi file có clientFileId riêng, bất biến qua rename/move.
Liên kết file gốc phải dùng telegramPeerId + telegramMessageId.
Không dùng tên file làm khóa định danh.
Không quét toàn bộ lịch sử mỗi lần mở ứng dụng.
Room là nguồn dữ liệu đọc nhanh cho giao diện; đồng bộ Telegram chạy nền.
Download/Preview phải truy xuất đúng message trước khi lấy media.
Không tuyên bố file còn khả dụng nếu message/media gốc không truy xuất được.
Không đưa session người dùng vào APK hoặc dùng chung session.
Không tự quyết định hành vi xóa message gốc khi chưa được phê duyệt.
14. Những quyết định còn mở
Các mục sau cần được chốt trước khi triển khai đầy đủ:
Peer lưu trữ: Saved Messages hay Private Channel.
Telegram client: TDLib hay MTProto tự triển khai.
Cách backup/restore metadata client-only.
Hành vi Delete: xóa khỏi thư viện hay xóa message gốc.
Phạm vi loại media/message được lập chỉ mục.
Cơ chế đồng bộ incremental cụ thể theo API/thư viện được chọn.
Quy tắc cache và vị trí lưu file tải xuống.
Tài liệu này mô tả mô hình và luồng hoạt động đã thống nhất; không coi các quyết định còn mở là lựa chọn kỹ thuật đã được phê duyệt.