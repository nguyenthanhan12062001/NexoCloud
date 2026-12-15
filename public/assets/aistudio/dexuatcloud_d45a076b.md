# Đề xuất nâng cấp NexoCloud 1.4.0

Phạm vi: đọc `TransferManager`, `TdLibTelegramGateway`, `SyncEngine`, `AutoBackupWorker`, `MetadataBackupManager`, `MainViewModel`, `FilesScreen`, `CommonComponents`.
Mức ưu tiên: 🔴 mất dữ liệu / lỗi nghiêm trọng · 🟠 nên làm sớm · 🟢 cải thiện trải nghiệm.
Ngữ cảnh: dùng cá nhân, **không phát hành lên CH Play** → không cần theo chính sách Google Play (xem mục 5).

---

## 1. Tính năng mới

### 1.1 Chọn tất cả khi nhấn giữ 🟠

**Hiện trạng:** nhấn giữ một file chỉ gọi `onToggleFileSelect` → vào selection mode. Header chế độ chọn (`FilesScreen.kt`, khoảng dòng 182–195) chỉ có nút ✕ và "Đã chọn n", **không có "Chọn tất cả"**. Trong Thùng rác, nhấn giữ bị tắt (`!isInTrash`) nên không chọn hàng loạt được.

**Thiết kế:**
- Header khi đang chọn: `✕` · `n / N` · nút **Chọn tất cả** (đổi thành **Bỏ chọn tất cả** khi đã chọn hết).
- "Tất cả" = mọi file đang hiển thị theo thư mục + bộ lọc + sắp xếp hiện tại (không phải toàn thư viện). Đổi thư mục thì xóa lựa chọn (code đã làm sẵn ở `MainViewModel` dòng ~350).
- Bỏ chọn hết thì tự thoát selection mode (vì `isSelectionMode = selectedFileIds.isNotEmpty()`).
- Mở rộng cho Thùng rác: cho nhấn giữ + chọn tất cả → Khôi phục / Xóa vĩnh viễn hàng loạt.

**ViewModel:**
```kotlin
fun toggleSelectAll(visibleIds: List<String>) {
    val current = _filesFilter.value.selectedFileIds
    val allSelected = visibleIds.isNotEmpty() && current.containsAll(visibleIds)
    _filesFilter.value = _filesFilter.value.copy(
        selectedFileIds = if (allSelected) emptySet() else visibleIds.toSet()
    )
}
```

**FilesScreen (header chế độ chọn):**
```kotlin
val visibleIds = remember(files) { files.map { it.clientFileId } }
val allSelected = visibleIds.isNotEmpty() &&
    filterState.selectedFileIds.containsAll(visibleIds)

Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    IconButton(onClick = onClearSelection) { Icon(Icons.Outlined.Close, null) }
    Text("${filterState.selectedFileIds.size} / ${visibleIds.size}",
        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
    TextButton(onClick = { onToggleSelectAll(visibleIds) }) {
        Icon(Icons.Outlined.SelectAll, null)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(if (allSelected) R.string.deselect_all else R.string.select_all))
    }
}
```
Cần: thêm tham số `onToggleSelectAll` cho `FilesScreen` + nối trong `MainActivity`; thêm 2 chuỗi `select_all`, `deselect_all` cho 9 ngôn ngữ (en, vi, zh, in, ja, ko, th, es, fr).

**Nâng cao (tùy chọn):** kéo ngón tay sau khi nhấn giữ để chọn dải file (drag-to-select) · "Đảo lựa chọn" · nhấn vào tiêu đề nhóm ngày để chọn cả nhóm.

### 1.2 Chọn thư mục ảo khi upload 🟠

**Hiện trạng:** `UploadConfirmationSheet` đã có danh sách thư mục đích, `folderId` được lưu trong task. Còn thiếu:
- Danh sách phẳng, cao tối đa 160dp, **không hiện đường dẫn** (hai thư mục `Du lịch` trong `2025` và `2026` nhìn giống hệt).
- Không tạo thư mục mới ngay trong sheet.
- Mặc định lấy thư mục đang mở → upload từ Home / Share thường rơi về thư mục gốc; không nhớ lần trước.
- `AutoBackupWorker` truyền `folderId = null` cứng → toàn bộ ảnh backup đổ ra thư mục gốc.
- Chưa thấy kiểm tra thư mục còn tồn tại khi ghi `FileEntity` (xóa thư mục giữa lúc đang upload có thể tạo file "mồ côi").

**Đề xuất:**
- Một `FolderPicker` dùng chung (upload, di chuyển, auto-backup): dạng cây, có breadcrumb, nút **Thư mục mới**, mục **Gần đây**.
- Auto-backup: cài đặt "Thư mục đích" + tùy chọn tự chia theo tháng (`Backup/2026/12`).
- Lúc ghi file: nếu `folderId` không còn tồn tại → về gốc và báo người dùng.
- Thư mục Vault chỉ hiện trong picker sau khi đã mở khóa.
- Direct Share: shortcut "Upload vào <thư mục>" ngay trong menu Chia sẻ của Android.

### 1.3 Công tắc chặn chụp màn hình 🟠

- Thêm vào **Cài đặt → Bảo mật**: "Chặn chụp màn hình" (bật/tắt tùy ý, mặc định **tắt**).
- Tùy chọn phạm vi: **Toàn app** hoặc **Chỉ Vault & Xem trước**.
- Khi bật: chặn chụp/quay màn hình và ẩn ảnh thu nhỏ trong danh sách ứng dụng gần đây.
- Lưu trong `SettingsStore`, áp dụng ngay khi đổi (không cần khởi động lại app).

```kotlin
// SettingsStore
val SECURE_SCREEN = booleanPreferencesKey("secure_screen")

// MainActivity
LaunchedEffect(preferences.secureScreen) {
    if (preferences.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
}
```
Cần thêm chuỗi cho 9 ngôn ngữ (tiêu đề + mô tả công tắc).

### 1.4 Tính năng bổ sung 🟢

- **Xem video không cần tải hết:** hiện ExoPlayer chỉ phát file local (`FilePreviewScreen`), dù README ghi "streaming". Làm `DataSource` đọc theo đoạn qua TDLib (`DownloadFile` với offset/limit).
- **Ràng buộc nguồn điện:** "chỉ upload khi đang sạc" và "pin trên X%" cho backup (hiện chỉ có Wi-Fi).
- **Xuất/nhập thư viện:** xuất metadata (thư mục, tag, yêu thích) ra file để chuyển máy hoặc đổi tài khoản Telegram.
- **Chia sẻ tạm thời:** link có hạn dùng cho file trong Shared Cloud.
- **Bảo vệ khi lỡ tay:** xác nhận thêm (hoặc PIN) trước khi "Xóa vĩnh viễn khỏi Telegram" vì không hoàn tác được.

---

## 2. Tốc độ upload và nguy cơ bị chặn

- Tốc độ cao tự nó không bị chặn. Telegram có `FLOOD_WAIT` (chờ N giây, không phải ban) và có thể **giảm tốc** tài khoản không Premium sau khi truyền khối lượng lớn.
- Telegram không công bố hạn mức tài khoản. Mức hiện tại (2 upload song song; auto-backup tối đa 15 file / 15 phút) khá nhẹ → rủi ro thấp.
- Dùng cá nhân nên API_ID chỉ của riêng bạn (không ảnh hưởng người khác). Nên dùng API_ID riêng, đọc API Terms của Telegram và tránh hành vi giống spam; điều này không phụ thuộc CH Play.
- Code chưa có xử lý riêng cho flood/throttle: lỗi → `FAILED`, retry reset về 0 byte.

**Cần làm:** đọc mã lỗi 420/`FLOOD_WAIT_X` → hiển thị đếm ngược và tự tạm dừng hàng đợi; backoff lũy tiến; giảm song song khi tốc độ tụt; nhận diện Premium (`User.isPremium`) để nâng giới hạn 2 GB → 4 GB (hiện hardcode `2000 MB`).

---

## 3. Lỗi cần sửa

| # | Mức | Vấn đề | Hướng sửa |
|---|-----|--------|-----------|
| 1 | 🔴 | Ảnh gửi bằng `InputMessagePhoto` → Telegram **nén lại**. Kết hợp "xóa bản gốc sau upload" = mất ảnh gốc chất lượng cao. | Gửi ảnh dạng `InputMessageDocument` (hoặc cho tùy chọn "giữ nguyên bản gốc", mặc định bật). |
| 2 | 🔴 | `AutoBackupWorker` ghi record "đã backup" **ngay khi xếp hàng**, không phải khi upload thành công → upload lỗi thì không bao giờ thử lại. Còn băm SHA-256 toàn bộ file mỗi 15 phút. | Ghi record khi `COMPLETED`; cache hash theo (uri, size, mtime). |
| 3 | 🔴 | `SyncEngine` chỉ nhập tối đa 1000 tin (lần đầu) / 300 tin (lần sau) rồi đẩy checkpoint lên mới nhất → thư viện lớn **mất file cũ vĩnh viễn**. Kiểm tra file bị xóa chỉ quét 30 file gần nhất. | Phân trang đủ, checkpoint theo trang; nghe `UpdateNewMessage` realtime; quét xóa theo lô. |
| 4 | 🟠 | Upload copy **cả file** vào cache + băm trước khi gửi (file 2 GB cần thêm 2 GB trống). Không resume; retry reset về 0. | Băm streaming; dùng đường dẫn trực tiếp khi có thể; lưu offset để resume. |
| 5 | 🟠 | PIN = SHA-256 **không salt**, 4–6 chữ số → dò ra tức thì. Vault chỉ khóa ở UI; file trên Telegram không mã hóa; backup metadata là JSON thuần. | PBKDF2/Argon2 + salt, khóa trong Android Keystore, giới hạn số lần thử; mã hóa Vault và metadata (AES-GCM). |
| 6 | 🟢 | Release không bật minify/R8; ảnh drawable trùng (`*_1796825482*.jpg`, ~3 MB) + file `.webp` 1,2 MB nằm ở thư mục gốc; 4 ABI; test chỉ 1 file. | Bật R8, xóa tài nguyên thừa, chỉ giữ ABI của máy (arm64-v8a), thêm test cho transfer/sync. |
| 7 | 🔴 | `TransferForegroundService` không có `onTimeout`. Android 15+ giới hạn dịch vụ `dataSync` khoảng 6 giờ/24 giờ (app có `targetSdk = 36`) → upload/backup dài có thể bị hệ thống buộc dừng, có thể crash. | Override `onTimeout` (lưu trạng thái, tự tiếp tục); hoặc hạ `targetSdk` ≤ 34 vì không lên CH Play (theo mình biết thì hành vi này chỉ áp dụng cho app target Android 15 trở lên). |
| 8 | 🟠 | File tải về lưu ở `getExternalFilesDir(DOWNLOADS)`: mất khi gỡ app, không hiện trong Gallery/Files, tốn gấp đôi dung lượng (cache TDLib + bản copy). | Lưu qua `MediaStore.Downloads` hoặc thư mục SAF; di chuyển thay vì copy khi có thể. |
| 9 | 🟠 | Không dọn cache TDLib (không thấy `OptimizeStorage`) → cache phình dần. | Đặt giới hạn dung lượng, tự xóa file ít dùng. |

---

## 4. Đề xuất trải nghiệm người dùng

**Chọn và thao tác hàng loạt**
- Thanh thao tác dưới cùng hiện **tổng dung lượng đã chọn** (ví dụ "12 file · 1,4 GB").
- Xóa / di chuyển có **Hoàn tác** (snackbar 5 giây) thay cho hộp thoại xác nhận.
- Thùng rác hiện "còn X ngày" trên từng file; hỗ trợ chọn nhiều.
- Kéo-thả file vào thư mục (hoặc nhấn giữ → "Di chuyển tới…").

**Upload / tải xuống**
- Hiện tốc độ + thời gian còn lại (ETA) cho từng task và trong thông báo.
- Tùy chọn "chỉ upload khi dùng Wi-Fi / đang sạc" cho cả upload thủ công.
- Nút Tạm dừng / Hủy ngay trong thông báo; gộp nhiều task thành một thông báo.
- Hiện thumbnail + dung lượng từng file trong màn hình xác nhận upload; cảnh báo file vượt giới hạn rõ ràng.
- Báo lỗi dễ hiểu: mất mạng, flood-wait (đếm ngược), hết dung lượng thiết bị.

**Tìm kiếm và duyệt**
- Thanh tìm kiếm: tên, tag, loại file, khoảng ngày (Room FTS), có lịch sử tìm kiếm.
- Chế độ **Dòng thời gian** theo ngày/tháng cho ảnh/video, thanh cuộn nhanh.
- Breadcrumb trên header Files (`Gốc › 2026 › Du lịch`); màu/biểu tượng thư mục.
- Ghi nhớ kiểu hiển thị (lưới/danh sách), cỡ lưới và sắp xếp theo từng thư mục.

**Xem trước**
- Vuốt trái/phải chuyển file trong cùng thư mục; zoom ảnh; xem PDF/văn bản trong app.
- Mở bằng ứng dụng khác, chia sẻ, đặt làm hình nền từ màn hình xem trước.

**Dọn dẹp và thông tin**
- Màn hình "Dung lượng": theo loại file, file lớn nhất, file trùng (SHA-256) → dọn 1 chạm.
- Quản lý cache offline: đặt giới hạn GB, tự xóa file ít dùng, ghim "luôn giữ offline".

**Truy cập nhanh và tiện dụng**
- Widget / Quick Settings tile "Upload nhanh"; ô trên Home hiện số task đang chạy.
- Phản hồi rung nhẹ khi vào chế độ chọn; hiệu ứng chọn mượt (scale + dấu tích).
- Hỗ trợ truy cập: `contentDescription` đầy đủ, chữ lớn, giao diện máy tính bảng / gập.
- Chế độ tối AMOLED; chủ đề theo màu nền hệ thống (đã có Dynamic Color).

---

## 5. Tận dụng việc không phát hành lên CH Play

- **`MANAGE_EXTERNAL_STORAGE` (quyền truy cập mọi file):** quét/backup thư mục trực tiếp không cần SAF; xóa file gốc sau upload gần như không cần hộp thoại xác nhận MediaStore; có thể bỏ phần xử lý `isReadOnlyPhotoPickerUri`.
- **`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`:** xin trực tiếp để backup nền ổn định.
- **`REQUEST_INSTALL_PACKAGES`:** tự tải và cài APK mới từ GitHub Releases (hiện `AppUpdateChecker` chỉ kiểm tra bản mới).
- **Backup tức thì:** dùng `ContentObserver` trên MediaStore để backup ngay khi có ảnh/video mới, thay vì quét mỗi 15 phút.
- **Hạ `targetSdk`** nếu muốn né các giới hạn nền mới (xem mục 3 #7).
- Giữ **một keystore ký cố định** để cài đè khi cập nhật; Play Protect có thể cảnh báo bản cài ngoài.
- Lưu ý: quyền rộng như trên chỉ nên dùng với bản tự build; chính sách API của Telegram vẫn áp dụng như cũ.

---

## 6. Cải tiến giao diện

Đối chiếu `GIAODIEN.MD` với code UI hiện tại (`Theme.kt`, `FilesScreen.kt`, `SettingsScreen.kt`, `CommonComponents.kt`).

### 6.1 Gộp "Tác giả" và "Giới thiệu ứng dụng" trong Cài đặt 🟠

**Hiện trạng** (`SettingsScreen.kt`, nhóm "Thông tin", dòng ~735–815):
- Dòng **Tác giả** và dòng **Giới thiệu ứng dụng** cùng mở một `AboutAppDialog` → trùng lặp.
- Dòng **Phiên bản** bấm không làm gì (`onClick = {}`), trong khi phiên bản đã hiện ở dòng "Kiểm tra cập nhật" và trong hộp thoại.
- Nhóm này trộn cả cập nhật, GitHub, giới thiệu, hướng dẫn → khó tìm.
- `about_description` (bản tiếng Anh) viết dữ liệu gốc "encrypted on Telegram MTProto": dễ gây hiểu nhầm, vì mã hóa ở đây là mã hóa đường truyền/phía máy chủ Telegram, không phải mã hóa đầu cuối do app thực hiện.

**Đề xuất:**
- Gộp thành **một dòng duy nhất** "Giới thiệu & Tác giả" (trailing: `v1.4.0`) → mở màn hình/bottom sheet "Giới thiệu".
- Tách nhóm: **Cập nhật** (tự động cập nhật, kênh, kiểm tra) và **Giới thiệu** (dòng gộp, mã nguồn GitHub, xem lại hướng dẫn).
- Nội dung màn hình "Giới thiệu": logo (`ic_nexocloud_emblem`), tên + phiên bản + kênh + `WORKFLOW_VERSION`, mô tả ngắn, **tác giả** (tên, liên kết GitHub), mã nguồn, **Nhật ký thay đổi** (từ `CHANGELOG.md`), giấy phép mã nguồn mở của thư viện dùng (TDLib, Coil, Room, Media3…).
- Nút "Sao chép thông tin phiên bản" (phiên bản, kênh, Android, ABI, model) để dán khi báo lỗi.
- Giấy phép: **phi thương mại** (đã cập nhật trên repo). Trong gói 1.4.0 đã gửi, README vẫn còn badge MIT và không có file `LICENSE` → đồng bộ lại badge/README, đưa file `LICENSE` vào bản phát hành và hiển thị loại giấy phép trong màn hình Giới thiệu.
- Sửa lại mô tả để nói đúng về mã hóa; xóa dòng chân trang lặp lại tên tác giả nếu đã có trong màn hình Giới thiệu.

```kotlin
SettingsGroup(title = stringResource(R.string.section_about)) {
    SettingsRow(
        icon = Icons.Outlined.Info,
        iconTint = NexoColors.TintPhoto,
        title = stringResource(R.string.about_and_author),   // "Giới thiệu & Tác giả"
        trailingText = "v${BuildConfig.VERSION_NAME}",
        onClick = { showAboutDialog = true }
    )
    SettingsDivider()
    SettingsRow(/* GitHub */)
    SettingsDivider()
    SettingsRow(/* Xem lại hướng dẫn */)
}
```
Cần thêm chuỗi `about_and_author` cho 9 ngôn ngữ; xóa dòng "Phiên bản" và "Tác giả" cũ; mở rộng `AboutAppDialog` (hoặc đổi thành màn hình riêng).

### 6.2 Thống nhất giao diện và bố cục 🟠

- Màu trong `Theme.kt` (nền `#F3F6FC`, nhấn `#1A6DFF`) khác đặc tả (`#F6F7FA`, `#2689D8`): chọn một bảng màu duy nhất, gom vào `NexoColors`.
- README nói dùng Window Size Classes nhưng code không có: máy tính bảng/màn hình gập đang hiển thị như điện thoại. Thêm bố cục nhiều cột / rail điều hướng cho màn hình rộng.
- Lưới file đang xếp bằng `chunked` trong `LazyColumn`, không dùng `LazyVerticalGrid` → cuộn danh sách lớn nặng hơn, không có tiêu đề dính. Chuyển sang `LazyVerticalGrid` + `stickyHeader` theo ngày/tháng + thanh cuộn nhanh.
- Header Files có quá nhiều nút icon (Vault, thư mục mới, lọc…): gom vào menu "⋮", để tiêu đề + breadcrumb thoáng.
- FAB "+" đang mở `DropdownMenu` nhỏ: dùng FAB bung nhiều lựa chọn (Ảnh/Video, Tệp, Thư mục mới, Chụp ảnh) hoặc bottom sheet.
- Thanh thao tác khi đang chọn: thêm "Chọn tất cả" (mục 1.1) và tổng dung lượng.

### 6.3 Cảm giác sử dụng 🟢

- Skeleton/shimmer khi tải danh sách và thumbnail (hiện chưa có).
- Vuốt để thao tác (trái: xóa, phải: yêu thích/di chuyển); kéo để làm mới đồng bộ.
- Rung nhẹ khi vào chế độ chọn; hiệu ứng chuyển cảnh khi mở ảnh xem trước (shared element).
- `animateContentSize`, hiệu ứng dấu tích chọn và thanh tiến trình upload mượt hơn.

### 6.4 Trạng thái trống, lỗi, tiến trình 🟢

- Màn hình trống dùng 3 ảnh JPG lớn (kèm bản trùng, ~3 MB): đổi sang minh họa vector nhẹ.
- Lỗi đang là chữ thô: dùng thẻ có biểu tượng + nút "Thử lại" ngay tại chỗ.
- Transfers: vòng tròn tiến trình + tốc độ + ETA từng file, nhóm theo trạng thái.

### 6.5 Hỗ trợ truy cập 🟢

- Có 64 chỗ `contentDescription = null`: phần lớn là icon trang trí, nhưng nút bấm đứng một mình (không kèm chữ) cần mô tả.
- Kiểm tra độ tương phản màu chữ phụ (`#64748B`, `#94A3B8`) trên nền; hỗ trợ cỡ chữ lớn.

---

## 7. Lộ trình gợi ý

1. **Sửa lỗi mất dữ liệu** (mục 3 #1–#3): ảnh bị nén, auto-backup, sync; xử lý `onTimeout` của dịch vụ nền (#7).
2. **Tính năng đang cần:** chọn tất cả khi nhấn giữ (1.1) + `FolderPicker` / thư mục đích auto-backup (1.2) + công tắc chặn chụp màn hình (1.3).
3. **Transfer engine v2:** hàng đợi bền bằng WorkManager, resume, xử lý flood-wait, nhận diện Premium (4 GB).
4. **Bảo mật:** PIN có salt + Keystore, mã hóa Vault và metadata.
5. **Sync v2 + tìm kiếm FTS + dòng thời gian.**
6. **Giao diện (mục 6):** gộp "Giới thiệu & Tác giả" (nhanh, ít rủi ro), thống nhất bảng màu, `LazyVerticalGrid` + tiêu đề dính, skeleton, vuốt/rung, bố cục màn hình rộng.
7. **Chất lượng:** tách `MainViewModel` (~1000 dòng) và `CommonComponents` (~2000 dòng), thêm DI, test, R8, dọn tài nguyên.
