# Kiểm tra 7 nhóm chức năng

## Chuẩn bị

1. Chạy backend hiện tại để Flyway áp dụng `V13__playlist_revision.sql`. Không sửa checksum migration đã chạy.
2. Chạy PostgreSQL, MinIO và server; tài khoản quản trị phải có role `ADMIN`.
3. Nối máy ảo với API và media (chạy lại sau mỗi lần khởi động máy ảo):

```powershell
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9000 tcp:9000
.\gradlew.bat :app:installDebug
```

Nếu `adb` chưa có trong PATH, dùng đường dẫn `<Android SDK>/platform-tools/adb.exe`.

## 1. Artist

Admin → Artists → mở nghệ sĩ → Edit. Sửa tên, chọn ảnh JPEG/PNG tối đa 5 MiB và lưu.
Không chọn ảnh mới sẽ giữ ảnh cũ. **Remove photo** xóa riêng ảnh.
**Delete** yêu cầu xác nhận; server trả 409 nếu nghệ sĩ vẫn được ghi credit trên release hoặc song.
Sau khi sửa, mở lại Search/Library/Player để kiểm tra tên và ảnh đã cập nhật.

API: `PUT /admin/artists/{id}` (multipart `data`, `file` tùy chọn),
`DELETE /admin/artists/{id}/avatar`, `DELETE /admin/artists/{id}`.

## 2. Release

Admin → Releases → mở release → Edit. Có thể sửa title, type, date, danh sách nghệ sĩ có thứ tự,
genres và cover. Bỏ qua file ảnh sẽ giữ cover hiện tại.
Delete có xác nhận và xóa cả bài hát, bình luận, liên kết thư viện; object media được đưa vào hàng đợi dọn dẹp.

API: `PUT /admin/releases/{id}` (multipart), `DELETE /admin/releases/{id}`.

## 3. Song đã xuất bản

Admin → Releases → mở release → chạm một bài hát. Sửa title, description và credit nghệ sĩ
(thêm, bỏ hoặc đổi thứ tự; phải có 1–20 nghệ sĩ). Audio và track number giữ nguyên.
Có thể Delete từ hộp chỉnh sửa. Bài đã xóa cũng bị bỏ khỏi queue, download, playlist và favorites.
Ảnh bài hát hiện dùng chung cover của release.

API JSON: `PUT /admin/releases/{releaseId}/songs/{songId}`
(`title`, `description`, `artistIds`); DELETE cùng đường dẫn.

## 4. Playlist

Library → mở playlist do tài khoản hiện tại sở hữu → menu → Edit.
Sửa tên, privacy, cover; bỏ bài bằng nút Remove, đổi thứ tự bằng giữ-kéo hoặc nút lên/xuống,
sau đó Save changes. Cancel bỏ bản nháp.

Mở cùng playlist ở hai thiết bị, lưu thiết bị thứ nhất rồi lưu bản cũ ở thiết bị thứ hai:
thiết bị thứ hai phải nhận thông báo playlist đã đổi và có nút tải lại bản mới, không ghi đè âm thầm.
`revision` từ GET được gửi lại trong PUT; server tăng revision khi thay đổi danh sách hoặc nội dung.
Menu **Save a copy** tạo playlist riêng tư mới với cùng danh sách bài; không sao chép cover.
Chỉ chủ playlist được sửa/xóa; người khác có thể sao chép playlist mà họ được phép xem.

## 5. Comments và replies

Phát một bài → mở Player → mở bảng bên dưới → Comments.
Gửi bình luận, Reply, tải thêm bình luận hoặc phản hồi. Chủ bình luận và ADMIN thấy nút Delete;
server kiểm tra lại quyền. Xóa bình luận gốc sẽ xóa cả replies. Khi đổi bài, danh sách đổi theo bài mới.
Mất mạng khi gửi phải giữ lại nội dung để thử lại.

## 6. Download và offline

Menu bài hát/release/playlist → Download. Android có thể hỏi quyền hiển thị thông báo.
Mở Library → Downloads để xem tiến độ, Retry, Cancel hoặc Remove.
Sau khi tải xong, ngắt mạng và phát lại bài từ Downloads: audio phải vẫn phát được.
Release/playlist có đủ tất cả bài đã tải sẽ hiện trong bộ lọc Downloaded.

Media3 lưu index và file trong bộ nhớ riêng của app, tách theo tài khoản.
App lưu URL API ổn định để mỗi lần cần mạng có thể lấy URL MinIO mới; không lưu URL ký có hạn vào download index.
Đăng xuất hoặc đổi tài khoản sẽ xóa bản tải và dừng queue cũ. Gỡ app cũng xóa các bản tải.
Bản tải dùng chất lượng đã chọn tại thời điểm tải; đổi cài đặt không tự chuyển mã file có sẵn.

## 7. Genre

Admin → Genres. Tìm theo tên, Add, Edit hoặc Delete.
Tên tối đa 100 ký tự; tên trùng bị từ chối. Đổi tên giữ slug ổn định.
Delete bỏ liên kết genre trên release, giữ nguyên release và song.

API: GET `/admin/genres?q=&page=0&size=20`, POST `/admin/genres`,
PUT/DELETE `/admin/genres/{id}`.

## Kiểm thử tự động

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:ktlintCheck
.\gradlew.bat :app:connectedDebugAndroidTest
```

`FeatureIntegrationTest` chỉ chạy khi truyền `featureIntegration=true`, dùng package riêng
(`'-Pnhajc.testInstall=true'`) và backend kiểm thử riêng. Không chạy luồng tạo/xóa fixture này trên dữ liệu thật.
Bài kiểm thử xác minh tải FLAC và phát hết bài với CacheDataSource không có upstream mạng,
đồng thời kiểm tra chỉnh playlist, revision, copy, bình luận và xóa bản tải khi đăng xuất.
Các bài kiểm thử UI kiểm tra Home, editor playlist và xác nhận/validation trong Admin.

## Kết quả kiểm tra của bản triển khai

- Backend: 149 tests, không có failure/error.
- Android JVM: 18 tests đạt.
- Máy ảo API 37: 22 tests đạt; 1 Admin smoke test được bỏ qua vì không có phiên ADMIN đang đăng nhập.
- HTTP với PostgreSQL/MinIO riêng: 57 kiểm tra đạt, gồm phân quyền và xử lý quan hệ khi xóa.
- Media3 phát hết file FLAC đã tải với nguồn cache không có upstream mạng.

Môi trường và tài khoản thử nghiệm được tách khỏi dữ liệu hiện tại, sau đó đã dọn.

Build APK chính, ktlint và Android lint đạt; lint không còn lỗi chặn build. Còn các cảnh báo về phiên bản dependency và tài nguyên cũ.

