# AeroLauncher

Màn hình chính kiểu desktop cho Android: icon và widget trên nhiều desktop, taskbar ở đáy, menu Start để tìm app, tất cả trên nền kính Aero.

<p align="center">
  <img src="docs/images/desktop.webp" width="30%" alt="Desktop với icon, widget và taskbar">
  <img src="docs/images/menu-start.webp" width="30%" alt="Menu Start với danh sách app và bảng chữ cái">
  <img src="docs/images/giao-dien-bien-sau.webp" width="30%" alt="Cài đặt giao diện kính với hình nền Biển sâu">
</p>

## Tính năng

### Desktop

- Nhiều desktop, vuốt ngang để chuyển. Nút cạnh Start cho xem tất cả để thêm, đổi tên hoặc xóa.
- Giữ vào chỗ trống để thêm app, thêm widget hoặc sắp xếp. Kéo icon và widget tới chỗ mới, sang desktop khác hoặc xuống taskbar.
- Widget nào cũng đổi cỡ được. Widget có phần cài đặt riêng thì chỉnh lại được sau khi thêm.
- Lỡ tay thì có Hoàn tác.
- Vuốt lên để mở menu Start, vuốt xuống để mở bảng thông báo và cài đặt nhanh của máy.

<p align="center">
  <img src="docs/images/cac-desktop.webp" width="30%" alt="Xem tất cả desktop">
  <img src="docs/images/sap-xep.webp" width="30%" alt="Sắp xếp và đổi cỡ widget">
  <img src="docs/images/them-widget.webp" width="30%" alt="Bảng thêm widget">
</p>

### Menu Start

- Gõ tắt là ra: `ytb` tìm YouTube, `mb` tìm MB Bank.
- Không cần mở bàn phím: bấm chữ cái đầu để lọc, chữ nào không còn app thì tự mờ đi.
- Xem app hay dùng hoặc theo từng danh mục. Giữ một app để đổi danh mục, ghim hoặc thêm vào desktop.

### Taskbar

- Ghim tối đa 3 app, luôn đứng yên. App vừa mở nằm bên phải, có vạch xanh, cuộn ngang được.
- Ba cỡ: nhỏ, vừa, lớn.

### Số thông báo trên icon

- Icon trên desktop, taskbar và menu Start hiện số thông báo đang chờ.
- Chỉ hoạt động khi bạn cho phép. Launcher chỉ đếm số, không lưu nội dung thông báo.

### Giao diện

- Chỉnh độ trong, độ mờ, vệt sáng, dải màu và màu của kính. Icon để màu gốc hoặc kiểu kính.
- Ba hình nền có sẵn, thêm được nhiều ảnh của bạn.
- Sao lưu bố cục ra file rồi khôi phục khi cần.

<p align="center">
  <img src="docs/images/tim-app.webp" width="30%" alt="Gõ tắt để tìm app">
  <img src="docs/images/so-thong-bao.webp" width="30%" alt="Số thông báo trên icon">
  <img src="docs/images/giao-dien-chieu-muon.webp" width="30%" alt="Cài đặt giao diện với hình nền Chiều muộn">
</p>

App không có quyền truy cập mạng, nên không gửi dữ liệu đi đâu.

## Cài đặt

Cần Android 12 trở lên. Giao diện bằng tiếng Việt, thiết kế cho điện thoại dùng dọc.

1. Tải file APK mới nhất ở trang [Releases](https://github.com/alfrededison/AeroLauncher/releases).
2. Mở file để cài. Máy hỏi thì cho phép cài app từ nguồn này.
   Nếu Google Play Protect chặn vì app có quyền đọc thông báo, hãy để Play Protect quét app rồi cài tiếp.
3. Mở AeroLauncher và chọn nó làm màn hình chính khi máy hỏi.

**Bật số thông báo trên icon:** bấm Start, mở cài đặt ở nút cạnh ô tìm, chọn tab **Desktop**, bật **Hiện số thông báo trên icon** rồi cho phép AeroLauncher trong cài đặt của máy.
Từ Android 13, nếu máy báo cài đặt bị hạn chế: mở **Thông tin ứng dụng** của AeroLauncher, bấm dấu ba chấm, chọn **Cho phép chế độ cài đặt bị hạn chế**, rồi bật lại.

**Quay về launcher cũ:** Cài đặt của máy, Ứng dụng, Chọn ứng dụng mặc định, Màn hình chính.

## Ghi công

- Font [Be Vietnam Pro](https://github.com/bettergui/BeVietnamPro), giấy phép [SIL Open Font License 1.1](licenses/BeVietnamPro-OFL.txt).
- [Jetpack Compose và các thư viện AndroidX](https://developer.android.com/jetpack/androidx), giấy phép Apache 2.0.

Ảnh trong trang này dùng dữ liệu và icon mẫu. Tên các app thuộc về chủ sở hữu của chúng.

## Giấy phép

Copyright (C) 2026 Nguyen Duc Hieu

[GPL-3.0](LICENSE): bạn được dùng, sửa và chia sẻ lại. Nếu phát hành bản đã sửa thì phải công khai mã nguồn theo cùng giấy phép.
