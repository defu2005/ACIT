# Nhật ký quyết định kỹ thuật

## 2026-12-02 — Đóng gói notice cho APK camera-test

- **Phạm vi.** Phụ thuộc runtime của APK kiểm thử độc lập và bằng chứng đóng gói R01.
- **Quyết định.** So sánh inventory đã duyệt với các artifact Gradle thực sự resolve. Đóng gói notice từ AAR CameraX, upstream Coroutines và các license đã có trong repo. Kiểm tra 12 mục trong APK theo đường dẫn và nội dung.
- **Lý do.** APK cũ có version marker nhưng thiếu tệp notice. Kotlin và libc++ có văn bản đã được đối chiếu ở dự án. Dùng lại các tệp này giúp tránh duy trì hai bản. Inventory dùng artifact runtime để loại các dependency chỉ dùng khi chạy instrumentation.
- **Bằng chứng.** [Gradle](../android/camera-test/build.gradle.kts) · [Bộ kiểm tra APK](../tools/check_camera_apk_notices.py) · [Nguồn notice](THIRD_PARTY_LICENSES.md).

## 2026-12-02 — Đo camera ảo trước camera vendor trên Gfxstream

- **Phạm vi.** Lab H04 khi dùng Gfxstream với host SwiftShader.
- **Quyết định.** Sau khi xác nhận ID vendor trong CameraService, chạy đăng ký, capture và tháo camera ảo trước phép capture vendor. Các cấu hình GPU khác tiếp tục chạy vendor cả trước và sau.
- **Lý do.** Lượt `6a38157` đã boot và tìm thấy provider. Khi thử camera vendor, renderer từ chối kích thước buffer và ADB mất kết nối trước khi lab gọi đăng ký fixture. Đổi thứ tự giúp xác định chính bước nào của camera ảo chạy được. Capture vendor sau teardown vẫn là điều kiện để toàn job đạt.
- **Bằng chứng.** [Log](https://github.com/defu2005/ACIT/actions/runs/46678394388/job/142752580617) · [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Chia phạm vi sửa cho các phiên Codex Cloud

- **Phạm vi.** Điều phối các phiên làm song song trên ACIT và nghiệm thu trên nhánh tích hợp.
- **Quyết định.** Dùng một SHA gốc cho mỗi đợt, nhánh riêng cho từng nhiệm vụ và một người điều phối hợp nhất. Giao một owner theo nhóm tệp, CI dùng chung và thiết bị vật lý. Kiểm tra lại kết quả trên SHA tích hợp.
- **Lý do.** Android, iOS và lab có phần kiểm thử độc lập, trong khi C ABI, workflow và tài liệu nghiệm thu có nhiều bên cùng sử dụng. Hợp nhất tuần tự giảm trùng lặp và giữ bằng chứng gắn với đúng SHA.
- **Phương án đã cân nhắc.** Phát triển tuần tự trong một phiên giảm số lần bàn giao nhưng kéo dài các việc có thể chạy độc lập. Cho mọi phiên đẩy lên nhánh chung khiến khó xác định thay đổi nào tạo hồi quy.
- **Bằng chứng.** [Kế hoạch và hướng dẫn bàn giao](CLOUD_AGENT_GUIDE.md) · [Danh sách công việc](../TASKS.md) · [Workflow xác minh](../.github/workflows/verification.yml).

## 2026-12-01 — Nạp liblog cùng backend Gfxstream từ host package

- **Phạm vi.** Kiểm tra phụ thuộc của backend Gfxstream từ host package AOSP khi chạy QEMU Rutabaga.
- **Quyết định.** Bổ sung `lib64/liblog.so` của cùng gói vào thư mục tìm kiếm thư viện riêng của lab. Ghi checksum và kiểm tra đường dẫn `ldd -r` báo cáo trước khi boot. Kiểm tra tên `libc++.so` cho backend từ host package và `libc++.so.1` cho backend đi kèm QEMU.
- **Lý do.** Lượt `f57a841` đã chọn đúng backend thử nghiệm nhưng không tìm thấy `liblog.so`. Gói host đã đối chiếu SHA-256 có sẵn thư viện này. Thêm riêng `liblog.so` giữ thứ tự tìm kiếm hiện tại cho các phụ thuộc còn lại.
- **Bằng chứng.** [Log job](https://github.com/defu2005/ACIT/actions/runs/46676656279/job/142746278918) · [Kiểm tra WSL](TEST_REPORT.md#hosted-verification) · [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Thử backend Gfxstream từ host package AOSP

- **Phạm vi.** QEMU Rutabaga trong lab camera AOSP 16968706.
- **Quyết định.** Thử thư viện Gfxstream ở `lib64/` trong cùng host package, với kiểm tra relocation và đường dẫn nạp trước khi boot. Giữ tùy chọn dùng Gfxstream đi kèm QEMU để đối chứng.
- **Lý do.** Lần chạy `5b64838` đã khởi tạo Vulkan, sau đó QEMU abort tại hàm xử lý cấu trúc extension của Gfxstream. Manifest dựng QEMU và manifest ảnh AOSP ghim các revision Gfxstream khác nhau. Khả năng tương thích của thư viện thay thế vẫn cần kiểm chứng.
- **Bằng chứng.** [Log job](https://github.com/defu2005/ACIT/actions/runs/46674210746/job/142737422055) · [Workflow](../.github/workflows/cuttlefish-lab.yml) · [Manifest QEMU](https://android.googlesource.com/device/google/cuttlefish_vmm/+/360473222a8700b6a935054b0c882cfbc2ba5701/qemu/manifest.xml).

## 2026-12-01 — Tóm tắt log lỗi Cuttlefish ngay trong job

- **Phạm vi.** Bước boot và kiểm tra provider trong lab Cuttlefish.
- **Quyết định.** Khi bước này thất bại, ghi trạng thái thoát, thông báo QEMU/Vulkan và phần cuối log kernel vào job log. Tiếp tục lưu log đầy đủ trong artifact.
- **Lý do.** Lần chạy `8ec8b06` đã nhận SwiftShader trên host nhưng hết thời hạn boot. Job log cần cho biết có dữ liệu từ kernel hay chưa để phân biệt lỗi khởi tạo VM với lỗi trong Android guest.
- **Bằng chứng.** [Job bị timeout](https://github.com/defu2005/ACIT/actions/runs/46639343364/job/142614113331) · [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Đối chiếu tính liên tục của báo cáo soak Android

- **Phạm vi.** Trình xác minh báo cáo cuối của soak Android.
- **Quyết định.** Đối chiếu thời gian chạy với số khoảng giữa các khung, khoảng cách callback lớn nhất và chu kỳ checkpoint 60 giây. Tính đến sai số làm tròn của kết quả instrumentation.
- **Lý do.** Một báo cáo 24 giờ có ngày giờ hợp lệ và một checkpoint vẫn chưa đủ nếu số checkpoint hoặc số khung mâu thuẫn với nhịp callback được báo.
- **Bằng chứng.** [Trình xác minh](../tools/run_android_soak.py) · [Kiểm thử báo cáo](../tests/android_soak_evidence_test.py).

## 2026-12-01 — Nạp thư viện SwiftShader từ host package Cuttlefish

- **Phạm vi.** Bước chuẩn bị Vulkan cho lab Gfxstream trên AOSP 16968706. Quyết định này thay thế cách tải QEMU riêng trong mục thử Gfxstream theo manifest.
- **Quyết định.** Dùng QEMU đi kèm host package sau khi so khớp ba checksum đã xác minh. Cung cấp thư viện C++ của host package dưới cả hai tên `libc++.so` và `libc++.so.1` trong thư mục riêng. Kiểm tra đường dẫn QEMU thực sự dùng và kiểm tra thiết bị Vulkan bằng cùng tài khoản chạy VM.
- **Lý do.** Hai thư viện C++ cùng SONAME, nhưng bản đi kèm QEMU thiếu symbol `std::__1::__hash_memory` mà SwiftShader cần. Dùng cùng một thư viện từ host package cho cả hai tên giúp QEMU khởi tạo Vulkan trong phép thử cục bộ. Ba binary QEMU, Rutabaga và Gfxstream trong gói khớp byte với bản Gitiles đã kiểm tra.
- **Bằng chứng.** [Artifact lab](https://github.com/defu2005/ACIT/actions/runs/46602268800/artifacts/15465031969) · [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Dùng thời lượng track video cho EOF trên iOS

- **Phạm vi.** Phát và lặp video cục bộ bằng AVAssetReader.
- **Quyết định.** Lấy thời lượng từ `AVAssetTrack.timeRange` của track video được chọn.
- **Lý do.** Luồng chỉ giải mã video. Thời lượng toàn tệp có thể kéo dài do audio và làm lặp khung cuối trước khi phát lại từ đầu.
- **Bằng chứng.** [Mã nguồn iOS](../ios/ACIT/FrameSource.swift) · [XCTest EOF và vòng lặp](../ios/ACITTests/PlaybackTests.swift) · [Nguồn fixture](CODE_PROVENANCE.md) · [Apple AVAssetTrack](https://developer.apple.com/documentation/avfoundation/avassettrack/timerange).

## 2026-12-01 — Báo trạng thái màn hình khóa trước khi chạy preview kiểm thử

- **Phạm vi.** Camera1, CameraX và preview NDK của APK kiểm thử Android.
- **Quyết định.** Hỏi KeyguardManager trước khi mở các phép thử cần bề mặt hiển thị. Báo lỗi rõ nếu màn hình khóa đang hiện.
- **Lý do.** Trên Redmi K40G, màn hình khóa giữ tiêu điểm. Các phép thử preview chờ hết thời hạn hoặc báo surface không hợp lệ, trong khi Camera2 và NDK nhận buffer thành công. Chặn sớm giúp phân biệt điều kiện chạy với lỗi camera.
- **Bằng chứng.** [Mã kiểm thử](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraInstrumentation.kt) · [Kết quả Redmi](TEST_REPORT.md#physical-android-device) · [Android KeyguardManager](https://developer.android.com/reference/android/app/KeyguardManager#isKeyguardLocked()).

## 2026-12-01 — Nhả reader iOS trước khi lặp video

- **Phạm vi.** Lặp lại nguồn AVC qua AVAssetReader.
- **Quyết định.** Đóng và nhả reader cùng các mẫu của vòng cũ trước khi khởi tạo vòng mới. Giữ nguyên session native để số thứ tự và đồng hồ đầu ra chạy liên tục.
- **Lý do.** Hai reader chồng thời gian sống có thể tranh tài nguyên decoder và giữ các pixel buffer của vòng cũ trong lúc nạp track. Việc nhả reader phải xảy ra cả khi mở lại bị hủy hoặc lỗi.
- **Bằng chứng.** [Luồng phát iOS](../ios/ACIT/Playback.swift) · [XCTest kiểm tra hai lần lặp](../ios/ACITTests/PlaybackTests.swift).

## 2026-12-01 — Thử Gfxstream với QEMU theo manifest Cuttlefish

- **Phạm vi.** Lab Virtual Camera trên bản AOSP 16968706.
- **Quyết định.** Dùng chế độ ANGLE trong guest và SwiftShader trên host với QEMU, Rutabaga và Gfxstream lấy từ revision `36047322` trong manifest. CI kiểm tra checksum và tùy chọn thiết bị trước khi boot.
- **Lý do.** Guest SwiftShader boot được nhưng fixture trả lỗi 95. Virgl cần DRM render node mà runner hiện có thiếu. QEMU 10.2.90 của AOSP có cả hai tùy chọn Rutabaga mà launcher của bản này dùng.
- **Bằng chứng.** [QEMU theo manifest](https://android.googlesource.com/device/google/cuttlefish_vmm/+/360473222a8700b6a935054b0c882cfbc2ba5701/qemu/) · [Workflow lab](../.github/workflows/cuttlefish-lab.yml). Boot và capture với cấu hình mới đang chờ chạy.

## 2026-12-01 — Kiểm tra codec cho benchmark bằng track thực

- **Phạm vi.** Benchmark AVC Android ở ba cấu hình kích thước và FPS.
- **Quyết định.** Đọc track của từng fixture ngay trước phép đo và dùng chung bộ chọn decoder với luồng phát. Khâu này chỉ đọc metadata và không tạo phiên decoder.
- **Lý do.** Chọn trước theo MIME có thể báo tên hoặc khả năng của một codec khác với codec mà MediaCodec mở cho track. Việc đọc metadata diễn ra ngoài khoảng thời gian đo.
- **Bằng chứng.** [Benchmark Android](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt) · [Bộ chọn decoder](../android/app/src/main/java/org/acit/SequentialVideoFrames.kt).

## 2026-12-01 — Chọn bộ giải mã Android theo định dạng track

- **Phạm vi.** Đường giải mã tuần tự dùng MediaCodec, gồm phát lại tương thích và đường AVC nghiêm ngặt trong phép thử.
- **Quyết định.** Chọn decoder qua `MediaCodecList.findDecoderForFormat` với metadata track và yêu cầu YUV linh hoạt.
- **Lý do.** APK `8cc5cab` chọn `c2.mtk.avc.decoder` theo MIME trên Redmi K40G. Giới hạn thấp nhất firmware công bố là 64×64, nhưng fixture AVC có kích thước 64×48. Codec khởi động rồi kết thúc mà không trả khung. Cùng máy chạy được ba cấu hình AVC lớn hơn.
- **Phương án khác.** Mã hóa ngoại lệ theo model hoặc theo tên codec. Dùng khả năng do Android công bố áp dụng được cho cả thiết bị và codec khác.
- **Bằng chứng.** [Mã chọn decoder](../android/app/src/main/java/org/acit/SequentialVideoFrames.kt) · [Kiểm thử thiết bị thật](TEST_REPORT.md#physical-android-device) · [Tài liệu Android MediaCodecList](https://developer.android.com/reference/android/media/MediaCodecList#findDecoderForFormat(android.media.MediaFormat)).

## 2026-12-01 — Đóng gói giấy phép Kotlin trong APK phát lại

- **Phạm vi.** APK debug và release của ứng dụng Android phát lại.
- **Quyết định.** Đặt giấy phép và danh mục thành phần trong thư mục asset của ứng dụng. CI so sánh từng tệp trong APK với bản theo dõi trong Git.
- **Lý do.** APK tại `a05ecb4` chứa định nghĩa lớp Kotlin Stdlib và JetBrains Annotations, còn thư mục giấy phép chỉ có libyuv. Danh mục nguồn Kotlin liệt kê thêm mã có nguồn gốc GWT, Guava, ThreeTenBP và Boost trong thư viện JVM.
- **Phương án khác.** Dùng một tệp Apache-2.0 chung cho GWT, Guava và Kotlin vì ba bản upstream có byte giống hệt nhau. Giữ riêng văn bản BSD và Boost.
- **Bằng chứng.** [APK đã kiểm tra](https://github.com/defu2005/ACIT/actions/runs/46566844668/artifacts/15449623539) · [Danh mục đóng gói](../android/app/src/main/assets/licenses/kotlin/COMPONENTS.txt) · [Cổng CI](../.github/workflows/verification.yml).

## 2026-12-01 — Kiểm tra ảnh và video từ camera iOS

- **Phạm vi.** Mở rộng XCTest trên iPhone/iPad thật sang chụp ảnh và ghi hình.
- **Quyết định.** Dùng `AVCapturePhotoOutput` và `AVCaptureMovieFileOutput` trong hai phiên nối tiếp. Kiểm tra JPEG qua ImageIO và video qua AVAssetReader, lưu số liệu pixel trung tâm và PTS vào xcresult.
- **Lý do.** Hai phiên độc lập tránh đòi thiết bị hỗ trợ nhiều đường xuất đồng thời. Bộ giải mã đọc dữ liệu thực do camera tạo sau khi callback hoàn tất.
- **Bằng chứng.** [XCTest](../ios/ACITTests/HardwareCameraTests.swift) và [điều kiện thiết bị](IOS.md).

## 2026-12-01 — Giữ tỷ lệ ảnh nguồn ở bộ giải mã Android

- **Phạm vi.** Chuyển ảnh tĩnh sang khung đầu ra theo fit hoặc fill.
- **Quyết định.** Chỉ giảm kích thước ảnh Android khi cạnh dài vượt giới hạn, dùng một hệ số chung cho hai chiều. Sau đó áp dụng transform đã có. Probe Android và iOS kiểm tra pixel giữa và mép của ảnh vuông trên đầu ra 16:9.
- **Lý do.** Resize theo cả hai chiều đầu ra làm mất tỷ lệ trước khi renderer kịp phân biệt fit với fill.
- **Bằng chứng.** [FrameSource Android](../android/app/src/main/java/org/acit/FrameSource.kt), [instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt) và [XCTest](../ios/ACITTests/PlaybackTests.swift).

## 2026-12-01 — Áp dụng độ phân giải và FPS mới

- **Phạm vi.** Đổi cấu hình đầu ra trong lúc playback đang mở.
- **Quyết định.** Cho chỉnh hai preset trước khi chọn nút restart. Đóng phiên hiện tại rồi mở nguồn từ đầu với cấu hình mới. Android dùng worker nối tiếp. iOS chờ producer cũ giải phóng tài nguyên.
- **Lý do.** Ranh giới phiên giữ kích thước buffer, sequence và timestamp nhất quán tại consumer. Nhãn restart thể hiện việc quay về đầu nguồn.
- **Phương án khác.** Đổi tại chỗ cần thương lượng format lại với consumer và bảo toàn vị trí decoder. ABI hiện tại cố định cấu hình mỗi phiên.
- **Bằng chứng.** [Kiểm thử Android](../android/app/src/androidTest/java/org/acit/ActivityFixture.kt), [XCTest](../ios/ACITTests/PlaybackTests.swift), [hướng dẫn](USER_GUIDE.md).

## 2026-12-01 — Bằng chứng đóng gói APK

- **Phạm vi.** Kiểm tra lại APK sau khi thêm libyuv, cho cả arm64-v8a và x86_64.
- **Quyết định.** Build cả release chưa ký, dùng công cụ Android SDK kiểm tra debug signature và ZIP alignment 16 KB. Kiểm tra load segment ELF và so từng byte notice đã đóng gói.
- **Lý do.** Kết quả đóng gói từ commit trước libyuv không chứng minh APK mới. Các bước dùng đúng NDK và build-tools đã ghim.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [hướng dẫn Android](https://developer.android.com/guide/practices/page-sizes).

## 2026-12-01 — Lập lịch playback theo deadline monotonic

- **Phạm vi.** Pacing Android và iOS cho cả preview và đầu nhận headless.
- **Quyết định.** Tính deadline kế tiếp từ deadline trước. Nếu xử lý đã vượt mốc, đặt lại tại thời điểm hiện tại. Pause và resume đặt lại mốc.
- **Lý do.** Tính lại từ lúc callback tỉnh ở mọi tick cộng dồn trễ scheduler. Giữ mốc liên tục giúp bám FPS mục tiêu khi tải cho phép, còn rebase tránh bù nhiều frame sau một lần nghẽn.
- **Bằng chứng.** [Android](../android/app/src/main/java/org/acit/Playback.kt), [iOS](../ios/ACIT/Playback.swift) và [benchmark](BENCHMARK.md#mobile-benchmark-harness).

## 2026-12-01 — Kiểm thử phiên dài và khởi động lại

- **Phạm vi.** Đo độ ổn định của luồng synthetic 720p/30 tại đầu nhận Android và iOS.
- **Quyết định.** Kiểm tra pixel và timestamp ở từng frame, thu dấu mốc CPU và bộ nhớ khi chạy lâu, rồi mở lại ba phiên để đo startup. CI chạy tám giây, thiết bị lab có thể cấu hình đến 24 giờ.
- **Lý do.** Probe kiểm tra tính liên tục của callback với bộ nhớ phía kiểm thử có kích thước cố định và đo đủ vòng đời đóng/mở.
- **Bằng chứng.** [Android](../android/app/src/androidTest/java/org/acit/PlaybackSoak.kt), [iOS](../ios/ACITTests/PlaybackSoakTests.swift) và [lệnh chạy](BENCHMARK.md#continuous-playback-and-restart).

## 2026-12-01 — Dừng decoder tuần tự Android

- **Phạm vi.** Dừng playback trong lúc mở video hoặc chờ MediaCodec trả buffer.
- **Quyết định.** Truyền cờ dừng đến source. Decoder kiểm tra trong vòng lấy frame và trả buffer qua `finally`. Nhánh tương thích chỉ mở khi phiên còn hoạt động. Worker sở hữu việc giải phóng.
- **Lý do.** Cờ dừng giúp thoát khỏi vòng poll mà vẫn đóng MediaCodec, extractor và bitmap trên cùng worker. Lời gọi MediaMetadataRetriever đang thực thi vẫn kết thúc theo Android.
- **Bằng chứng.** [Decoder](../android/app/src/main/java/org/acit/SequentialVideoFrames.kt) và [regression probe](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt).

## 2026-12-01 — Chọn backend và kiểm tra khả dụng

- **Phạm vi.** Khởi chạy các backend playback và hiển thị điều kiện của backend kiểm thử trên Android và iOS.
- **Quyết định.** Tập trung cấu hình nguồn theo kiểu backend. Android kiểm tra JNI khi xác định khả dụng và chỉ tạo phiên ở backend đã mở. iOS chỉ dựng phiên khi backend có nguồn hợp lệ. Emulator trong app luôn dùng pattern, kể cả khi người dùng đã chọn video ở chế độ khác.
- **Lý do.** Điều kiện khởi chạy, nguồn thực tế và thông tin hiển thị dựa trên cùng lựa chọn backend. Backend lab cần test host riêng.
- **Bằng chứng.** [Android manager](../android/app/src/main/java/org/acit/PlaybackBackends.kt), [iOS routing](../ios/ACIT/Playback.swift), [kiểm thử Android](../android/app/src/androidTest/java/org/acit/ActivityFixture.kt), [XCTest](../ios/ACITTests/PlaybackTests.swift).

## 2026-12-01 — Cài lại probe sau mỗi lần boot AVD

- **Phạm vi.** Khởi chạy Camera2 và kiểm tra camera vắng mặt ở lần boot PNG.
- **Quyết định.** Cài APK và APK instrumentation, rồi cấp quyền CAMERA sau khi mỗi cấu hình AVD khởi động.
- **Lý do.** Run đã chạy qua tất cả probe ở lần boot video nhưng Android không tìm thấy instrumentation ở lần boot tiếp theo.
- **Bằng chứng.** [Log CI](https://github.com/defu2005/ACIT/actions/runs/46421209839/job/141856561218) và [workflow](../.github/workflows/verification.yml).

## 2026-11-30 — Kiểm tra pause và resume khi ghi hình CameraX

- **Phạm vi.** Xác minh vòng đời bản ghi trên ứng dụng kiểm thử độc lập.
- **Quyết định.** Chờ Recorder có dữ liệu trước khi pause, xác nhận callback Pause và Resume, rồi chờ dữ liệu mới trước khi hoàn tất và giải mã tệp.
- **Lý do.** Callback và thời lượng bổ sung chứng minh bản ghi tiếp tục chạy sau pause. Kiểm tra pixel MP4 vẫn xác minh dữ liệu tại consumer.
- **Bằng chứng.** [Probe ghi hình](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraXRecording.kt), [tài liệu](CAMERA_API_HOOKING.md).

## 2026-11-30 — Giới hạn SME khi build libyuv bằng NDK r27

- **Phạm vi.** Sửa lỗi biên dịch libyuv arm64 trên CI Android.
- **Quyết định.** Đặt `CAN_COMPILE_SME=FALSE` khi Android dùng Clang dưới 19. CMake của libyuv sẽ dùng nhánh tắt SME có sẵn.
- **Lý do.** NDK r27 vượt qua probe C của libyuv nhưng báo lỗi attribute và thanh ghi SME khi biên dịch file C++. NEON vẫn được biên dịch cho arm64.
- **Phương án khác.** Nâng NDK sẽ thay đổi toolchain của toàn bộ ứng dụng. Tắt toàn bộ ARM SIMD sẽ bỏ cả phần NEON.
- **Bằng chứng.** [Lỗi arm64 CI](https://github.com/defu2005/ACIT/actions/runs/46420633659/job/141854576697), [CMake tích hợp](../cmake/Libyuv.cmake).

## 2026-11-30 — Xác minh camera lab theo ID

- **Phạm vi.** Kiểm tra độc lập camera AOSP/Cuttlefish sau khi môi trường lab đã đăng ký camera.
- **Quyết định.** Chọn đúng Camera2 ID đã chỉ định và chạy kiểm tra đỏ ở YUV lẫn JPEG. Ghi fingerprint, ABI, loại build và output instrumentation.
- **Lý do.** Chọn theo hướng có thể mở nhầm camera có sẵn. Kiểm tra exact ID phù hợp với yêu cầu lab đăng ký riêng.
- **Phương án khác.** Chỉ dùng metadata sẽ xác nhận ID hiện diện nhưng thiếu bằng chứng dữ liệu đã đi qua đầu nhận.
- **Bằng chứng.** [Collector](../tools/check_camera_lab.py), [hướng dẫn](CAMERA_HAL_INJECTION.md#verify-a-registered-lab-camera) và [workflow](../.github/workflows/verification.yml).

## 2026-11-30 — Nguồn archive libyuv và tải CI Android

- **Phạm vi.** Sửa lỗi tải trước khi build Android. Mục này thay thế lựa chọn nguồn archive Gitiles trong quyết định giải mã tuần tự.
- **Quyết định.** Giữ cùng revision libyuv và lấy tar từ mirror GitHub với SHA-256 cố định. Cache Gradle trên runner và thử lại đúng một lần khi log báo HTTP 429. Xếp hàng job Android theo nhánh để lần chạy mới không ngắt một lần đang thu bằng chứng.
- **Lý do.** Gitiles trả nhiều hash nén cho cùng revision. Hai lượt tải mirror trả cùng hash, và 201 tệp giải nén giống với archive upstream ở từng byte. Maven Central từng trả 429 trong lúc tải thư viện.
- **Bằng chứng.** [Pin CMake](../cmake/Libyuv.cmake), [log hash](https://github.com/defu2005/ACIT/actions/runs/46420000550/job/141852412527), [log Maven](https://github.com/defu2005/ACIT/actions/runs/46419655541/job/141851214763).

## 2026-11-30 — Fixture kiểm tra PTS Android

- **Phạm vi.** Kiểm tra frame được chọn theo thời gian nguồn và tua về đầu sau EOF.
- **Quyết định.** Tạo clip AVC 12 khung bằng FFmpeg, chuyển từ đỏ sang xanh tại 400 ms. Instrumentation ép dùng MediaCodec, kiểm tra pixel ở các mốc khác nhau và xác minh màu đỏ sau rewind.
- **Lý do.** Clip một màu kiểm tra được chuyển đổi và giao frame. Clip đổi màu phát hiện decoder đang trả lại cùng một khung khi PTS tăng.
- **Bằng chứng.** [Fixture và cách tái tạo](CODE_PROVENANCE.md), [instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt).

## 2026-11-30 — Render trực tiếp nguồn tổng hợp iOS

- **Phạm vi.** Cải thiện benchmark iOS cho nguồn color bars ở 720p và 1080p.
- **Quyết định.** Cache một hàng RGBA rồi sao chép vào buffer callback hiện có. Vẽ marker trong cùng buffer. Tiếp tục dùng Core Image cho frame media hoặc khi có xoay, lật.
- **Lý do.** Benchmark simulator trước thay đổi chỉ đạt 1,29–2,02 FPS với chuỗi compositing Core Image. Đường trực tiếp giữ pixel và callback contract, đồng thời bỏ công việc compositing toàn khung ở cấu hình mặc định.
- **Phương án khác.** Tối ưu đồ thị shader vẫn phụ thuộc đường render của simulator. Đường buffer giúp thu số liệu mới trước khi tối ưu trên thiết bị thật.
- **Bằng chứng.** [Nguồn iOS](../ios/ACIT/FrameSource.swift), [XCTest](../ios/ACITTests/PlaybackTests.swift) và [baseline](BENCHMARK.md#hosted-baseline).

## 2026-11-30 — Giải mã video Android theo thứ tự

- **Phạm vi.** Luồng đọc video của playback Android từ URI người dùng chọn.
- **Quyết định.** Ưu tiên MediaExtractor và MediaCodec để lấy frame theo PTS. Dùng libyuv được ghim SHA để đổi YUV sang RGBA. Giữ MediaMetadataRetriever cho các đầu vào cần tương thích.
- **Lý do.** Đọc tuần tự giảm seek trong đường phổ biến. Hai bitmap được dùng lại cho frame hiện tại và frame kế tiếp.
- **Phương án khác.** Giữ cách seek từng khung làm mặc định sẽ tiếp tục mất lợi thế của decoder tuần tự. Tự viết chuyển đổi YUV sẽ phải duy trì thêm tối ưu kiến trúc và ma trận màu.
- **Bằng chứng.** [ADR](ADR/0003-android-sequential-video.md), [mã giải mã](../android/app/src/main/java/org/acit/SequentialVideoFrames.kt), [bản ghim upstream](../cmake/Libyuv.cmake).

## 2026-11-30 — Fixture ảnh và camera vắng mặt trên AVD

- **Phạm vi.** Kiểm tra Camera2 khi AVD cung cấp ảnh và khi một hướng camera bị tắt.
- **Quyết định.** Khởi động lại AVD kiểm thử với PNG đỏ ở camera sau và `none` ở camera trước, tách log từng lần boot. Nếu emulator thiếu tùy chọn ảnh thì ghi skip cho fixture ảnh và vẫn kiểm tra camera trước vắng mặt.
- **Lý do.** Consumer đọc lại pixel YUV và JPEG qua Android API. Kiểm tra danh sách camera xác thực cấu hình camera bị tắt tại đầu nhận.
- **Phương án khác.** Chỉ truyền ID sai đến API sẽ kiểm tra lỗi tham số, không chứng minh cấu hình AVD thiếu một hướng camera.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [Camera2 fixture](../android/test-support/src/main/java/org/acit/CameraFixture.kt) và [Android Emulator](https://developer.android.com/studio/run/emulator-commandline).

## 2026-11-30 — Benchmark callback trên Android và iOS

- **Phạm vi.** Đo baseline tại consumer với các preset 720p/30, 1080p/30 và 1080p/60.
- **Quyết định.** Thu 60 mốc thời gian liên tiếp từ callback headless và xác minh timestamp media, sequence, kích thước. Báo FPS thực, thời gian khởi động và độ lệch p95 so với khoảng cách khung danh nghĩa.
- **Lý do.** Phép đo chạy qua pipeline app và có thể lặp lại trên CI hoặc thiết bị thật.
- **Phương án khác.** Đo FPS preview sẽ đo thêm việc xếp hàng UI. Benchmark tách phần xử lý khỏi việc trình bày trên màn hình.
- **Bằng chứng.** [Android harness](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt), [iOS harness](../ios/ACITTests/PlaybackBenchmarkTests.swift) và [định nghĩa](BENCHMARK.md#mobile-benchmark-harness).

## 2026-11-30 — Chẩn đoán hiệu năng playback trên thiết bị

- **Phạm vi.** Đo FPS giao frame, thời gian đến callback và drop của preview ở Android và iOS.
- **Quyết định.** Tính FPS từ sequence và khoảng cách thời gian monotonic giữa hai callback, đặt lại phép đo sau pause/resume. Đo thời gian xử lý của từng frame từ lúc bắt đầu tick đến callback native.
- **Lý do.** Đồng hồ media thể hiện thời gian phát, còn đồng hồ hệ thống đo thời gian xử lý và tốc độ thực tế trên thiết bị.
- **Phương án khác.** Dùng FPS đã cấu hình sẽ bỏ qua ảnh hưởng của decode và tải. Đo đến màn hình cần thêm timestamp từ hệ thống hiển thị.
- **Bằng chứng.** [Android](../android/app/src/main/java/org/acit/Playback.kt), [iOS](../ios/ACIT/Playback.swift), [định nghĩa phép đo](BENCHMARK.md#mobile-playback-diagnostics).

## 2026-11-30 — Kiểm thử media đa định dạng ở host

- **Phạm vi.** Xác minh khung giải mã thực đi qua C ABI nhiều plane.
- **Quyết định.** Tái sử dụng FFmpeg để tạo RGBA, BGRA, NV12, NV21 và I420. Mở rộng công cụ consumer với đối số định dạng tùy chọn và giữ nguyên cách gọi RGBA hiện có.
- **Lý do.** Bài tích hợp kiểm tra nội dung byte tại tiến trình nhận và phát hiện khung bị cắt, bổ sung cho unit test kiểm tra stride và bộ nhớ dùng chung.
- **Phương án khác.** Chỉ dùng mảng dữ liệu unit test dễ kiểm soát nhưng thiếu đường mã hóa và giải mã. YUV_420_888 với plane alias vẫn được kiểm thử bằng unit test và Android NDK.
- **Bằng chứng.** [Consumer](../tools/frame_consumer.cpp), [kiểm thử FFmpeg](../tests/media_delivery.py) và [kết quả](TEST_REPORT.md#native-host).

## 2026-11-30 — Đầu ra JPEG Camera2

- **Phạm vi.** Kiểm tra capture YUV và JPEG trong cùng phiên Camera2.
- **Quyết định.** Thêm ImageReader JPEG với kích thước hỗ trợ nhỏ nhất. YUV chạy qua repeating request, còn JPEG dùng TEMPLATE_STILL_CAPTURE. Đầu nhận giải mã JPEG và kiểm tra pixel đỏ khi dùng fixture video.
- **Lý do.** Ghi nhận được đầu ra camera sau nén và phát hiện lỗi khi cấu hình hai stream.
- **Phương án khác.** Chụp qua một phiên riêng sẽ kiểm tra được JPEG nhưng bỏ qua khả năng cấu hình hai đầu ra trong một phiên.
- **Bằng chứng.** [Camera2 fixture](../android/test-support/src/main/java/org/acit/CameraFixture.kt), [API Android](https://developer.android.com/reference/android/hardware/camera2/CameraDevice).

## 2026-11-30 — Kiểm thử ghi hình CameraX

- **Phạm vi.** Xác minh video ghi từ camera trước và sau trên ứng dụng kiểm thử.
- **Quyết định.** Dùng CameraX Recorder 1.5.3. Sau bước JPEG, thay các use case chụp và phân tích bằng preview và VideoCapture, ghi file tạm và giải mã điểm ảnh ở giữa khung.
- **Lý do.** Hai cấu hình phù hợp hơn với thiết bị có giới hạn số luồng. Giải mã MP4 kiểm tra được đầu ra sau bộ mã hóa và muxer.
- **Phương án khác.** Giữ đồng thời cả bốn use case tăng yêu cầu cấu hình stream. Chỉ kiểm tra callback ghi thành công sẽ thiếu bằng chứng pixel.
- **Bằng chứng.** [Probe ghi hình](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraXRecording.kt) và [CameraX Recorder](https://developer.android.com/media/camera/camerax/video-capture).

## 2026-11-30 — Kiểm thử AVCaptureSession trên iOS

- **Phạm vi.** Xác nhận camera vật lý trước và sau giao frame cho consumer native.
- **Quyết định.** Bắt đầu phiên do XCTest sở hữu, khóa CVPixelBuffer chỉ đọc trong callback và chuyển view BGRA cho core. XCTest bỏ qua bài camera thật trên simulator.
- **Lý do.** AVCaptureVideoDataOutput quản lý định dạng và khung đến từ cảm biến. Consumer kiểm tra riêng timestamp nguồn và media time của core.
- **Phương án khác.** Chạy playback tổng hợp trên simulator vẫn tự động hóa được kiểm thử pipeline media. Camera vật lý cần thiết bị ký và quyền camera.
- **Bằng chứng.** [XCTest](../ios/ACITTests/HardwareCameraTests.swift), [hướng dẫn](IOS.md) và [AVFoundation](https://developer.apple.com/documentation/avfoundation/avcapturevideodataoutput).

## 2026-11-30 — Kiểm thử đầu nhận camera NDK

- **Phạm vi.** Đọc khung thực qua camera2ndk ở ứng dụng Android kiểm thử.
- **Quyết định.** Dùng AImageReader, chuyển ba plane mượn bộ nhớ vào core và kiểm tra timestamp cảm biến riêng với media time.
- **Lý do.** Cùng một phép kiểm thử xác minh NDK camera, pixel tại consumer và đường giao YUV thật của core.
- **Phương án khác.** Copy sang packed RGBA sẽ thay đổi format và thêm chi phí trước điểm kiểm tra.
- **Bằng chứng.** [NDK probe](../android/camera-test/src/main/cpp/ndk_camera.cpp), [API Android](https://developer.android.com/ndk/reference/group/camera) và [workflow](../.github/workflows/verification.yml).

## 2026-11-30 — Tích hợp CameraX

- **Phạm vi.** Preview, phân tích YUV và chụp JPEG trong ứng dụng kiểm thử riêng.
- **Quyết định.** Dùng CameraX 1.5.3 qua Google Maven. Kiểm tra trên Activity có lifecycle với PreviewView, ImageAnalysis và ImageCapture.
- **Lý do.** CameraX quản lý phiên theo lifecycle và backpressure. Harness xác minh dữ liệu qua API thực.
- **Phương án khác.** Fork sample Compose sẽ kéo thêm UI và logic đo sáng. Dùng riêng Camera2 sẽ thiếu đường chạy CameraX.
- **Bằng chứng.** [Nghiên cứu](OPEN_SOURCE_RESEARCH.md), [xuất xứ](CODE_PROVENANCE.md) và [harness](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraXFixture.kt).

## 2026-11-30 — Kiểm thử Camera1

- **Phạm vi.** Camera1 preview, frame callback, JPEG và phục hồi preview trên ứng dụng kiểm thử riêng.
- **Quyết định.** Dùng Camera1 chính thức, SurfaceView và buffer callback NV21. Ghi thời điểm callback bằng đồng hồ monotonic và kiểm tra preview sau khi chụp.
- **Lý do.** Harness cần đọc callback từ thiết bị camera thật của môi trường kiểm thử. Camera1 không cung cấp timestamp sensor trong preview callback.
- **Phương án khác.** Camera2 ImageReader có timestamp trong frame nhưng không kiểm tra được hợp đồng của Camera1.
- **Bằng chứng.** [Harness](../android/camera-test/src/androidTest/java/org/acit/cameratest/LegacyCameraFixture.kt), [API Android](https://developer.android.com/reference/android/hardware/Camera) và [CI](../.github/workflows/verification.yml).

## 2026-11-30 — Đầu nhận khung hình Android

- **Phạm vi.** Kiểm thử luồng media JNI ở một đầu nhận không cần giao diện.
- **Quyết định.** Thêm `PlaybackSink` đồng bộ với buffer chỉ đọc tại callback JNI, tái sử dụng pipeline sản xuất hiện có.
- **Lý do.** Đo đầu ra thật trước thao tác cấp bitmap preview và cung cấp metadata cho đầu nhận.
- **Phương án khác.** Kênh IPC sẽ thêm sao chép hoặc cơ chế chia sẻ bộ nhớ và quyền truy cập. Mốc này dùng consumer cùng tiến trình và Camera2 có ứng dụng kiểm thử riêng.
- **Bằng chứng.** [Playback](../android/app/src/main/java/org/acit/Playback.kt), [instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [giao ước](CAMERA_INJECTION.md).

## 2026-11-30 — Đầu nhận khung hình iOS

- **Phạm vi.** Chuyển khung AVAssetReader đến mã kiểm thử thuộc ứng dụng.
- **Quyết định.** Cung cấp callback đồng bộ ngay tại đầu ra native, cho phép gọi riêng hoặc cùng preview. Dùng lại fixture AVC hiện có trong XCTest.
- **Lý do.** Kiểm tra được pixel và metadata mà không cần tạo CGImage cho consumer headless. Lỗi consumer trả về caller và kết thúc phiên theo giao ước native.
- **Phương án khác.** Một hàng đợi bất đồng bộ cho raw frame sẽ cần quyền sở hữu bộ đệm và chính sách bỏ khung riêng. Callback mượn dữ liệu phù hợp với kiểm tra đồng bộ hiện tại.
- **Bằng chứng.** [Playback](../ios/ACIT/Playback.swift), [XCTest](../ios/ACITTests/PlaybackTests.swift) và [giao ước](CAMERA_INJECTION.md).

## 2026-11-30 — Consumer Camera2 độc lập

- **Phạm vi.** Kiểm tra khung camera của AVD qua một ứng dụng Android có package riêng.
- **Quyết định.** Tái sử dụng Camera2 fixture của bộ kiểm thử hiện tại trong APK `org.acit.cameratest`. CI xác định AVD home và thêm Android platform-tools vào PATH trước khi chạy.
- **Lý do.** ImageReader của consumer đọc dữ liệu YUV, kích thước và timestamp từ camera mà Android cung cấp. Log run trước cho thấy launcher thiếu AVD và `adb`.
- **Phương án khác.** Giữ fixture duy nhất trong instrumentation của ACIT sẽ gắn đường kiểm tra với package của ACIT. Dùng một ứng dụng riêng vẫn cho phép dùng chung phần thu nhận.
- **Bằng chứng.** [Consumer](../android/camera-test/), [workflow](../.github/workflows/verification.yml) và [run chẩn đoán](https://github.com/defu2005/ACIT/actions/runs/46390127342).

## 2026-11-30 — Đồng bộ workspace ACIT

- **Phạm vi.** Cấu hình Git cục bộ cho workspace ACIT mới khởi tạo.
- **Quyết định.** Thêm `origin` trỏ tới `defu2005/ACIT`, thiết lập `main` theo dõi `origin/main` và kiểm tra đồng bộ bằng `git pull --ff-only`.
- **Lý do.** Workspace chỉ có `.git`, chưa có commit hoặc remote. GitHub xác nhận `main` là nhánh mặc định. Cấu hình nhánh theo dõi giúp các lần pull sau dùng đúng nguồn.
- **Phương án khác.** Tải ZIP chỉ cung cấp snapshot. Clone sang thư mục khác sẽ tách mã khỏi workspace hiện tại.
- **Bằng chứng.** [Commit đã đồng bộ](https://github.com/defu2005/ACIT/commit/c02dc00b36400e0dd5703e1219fba659577db99d). `git rev-list --left-right --count HEAD...origin/main` trả về `0 0`.

## 2026-11-30 — Kiểm tra bản dựng host

- **Phạm vi.** Kiểm tra core C++20 và luồng phân phối khung hình tại commit `c02dc00`.
- **Quyết định.** Chạy CMake/CTest trên Ubuntu 24.04 qua WSL2. Dùng FFmpeg Linux 7.0.2 từ gói `imageio-ffmpeg` 0.6.0 và xác minh SHA-256 của gói. Giữ công cụ và đầu ra trong thư mục `build/` đã được Git bỏ qua.
- **Lý do.** WSL có sẵn CMake và GCC cho quy trình Linux của dự án. CTest cần FFmpeg Linux để chạy đủ bộ kiểm tra host.
- **Phương án khác.** Cài toolchain C++ riêng trên Windows hoặc cài FFmpeg toàn hệ thống trong WSL. Cả hai đều thay đổi môi trường rộng hơn phạm vi kiểm tra.
- **Bằng chứng.** Hai bài `session` và `media_delivery` đều đạt. Bài kiểm tra media đối chiếu 12 khung MP4 và một khung PNG, đồng thời xác minh từ chối dữ liệu thiếu. Xem [cấu hình CTest](../CMakeLists.txt), [bài kiểm tra media](../tests/media_delivery.py) và [log chạy](../build/host/Testing/Temporary/LastTest.log).


## 2026-11-30 — CI Android, iOS và Linux

- **Phạm vi.** Xác minh build và runtime theo từng commit.
- **Quyết định.** Dùng GitHub-hosted Linux với CTest và AVD có KVM, macOS với XcodeGen và XCTest. Lưu log, APK, dependency report và xcresult theo SHA.
- **Lý do.** Build và kiểm thử native đã tái lập được trên máy hiện tại. Hai nền tảng di động cần runtime phù hợp để thu bằng chứng tại consumer.
- **Phương án khác.** Self-hosted runner có thể ghép thiết bị vật lý, nhưng hiện dự án chưa có runner thiết bị đã xác nhận. Tách yêu cầu đó khỏi CI simulator.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [hướng dẫn](BUILD.md#continuous-integration) và [bài kiểm thử iOS](../ios/ACITTests/PlaybackTests.swift). Actionlint kiểm tra cú pháp workflow. Trạng thái build và runtime theo run trên GitHub.

## 2026-11-30 — Hợp đồng khung hình nhiều plane

- **Phạm vi.** Chuyển khung packed và YUV 4:2:0 từ producer đến consumer native.
- **Quyết định.** Mở rộng C ABI bằng frame view mượn dữ liệu cùng stride riêng theo plane. Giữ API RGBA cho các bridge hiện có. Format và kích thước được chọn khi bắt đầu phiên.
- **Lý do.** Core cần mô tả và kiểm tra vùng dữ liệu mà SDK cung cấp, kể cả U/V cùng allocation. Có thể chuyển tiếp dữ liệu trực tiếp tới consumer đồng bộ.
- **Phương án khác.** Chuẩn hóa mọi khung qua libyuv có thể hữu ích khi cần đổi format. Mốc này xác minh hợp đồng chuyển tiếp và chưa cần thực hiện chuyển đổi.
- **Bằng chứng.** [ADR](ADR/0002-borrowed-frame-planes.md), [API](API_REFERENCE.md), [bài kiểm tra](../tests/session_test.cpp) và [kết quả](TEST_REPORT.md#native-host).

## 2026-12-01 — Kiểm thử Android ở API tối thiểu

- **Phạm vi.** JNI, consumer headless, activity và đường phát H.264 có metadata xoay trên Android API 29 và 35.
- **Quyết định.** Chạy cùng APK và bộ kiểm thử phát trên hai AVD có KVM. Dùng file AVC xoay 90 độ để luồng phát chọn `MediaMetadataRetriever`, qua đó gọi phương thức công khai tương ứng với mỗi phiên bản Android.
- **Lý do.** API 29 dùng overload lấy bitmap khác API 30 trở lên. CI trên API 35 trước đây chưa thực thi được nhánh đó.
- **Phương án khác.** Kiểm tra tĩnh hoặc mô phỏng giá trị phiên bản không chạy được decoder của API 29.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [kiểm thử tại consumer](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt) và [fixture](CODE_PROVENANCE.md). Log API 29 nằm trong artifact Android dưới tên `instrumentation-api29.txt`.

## 2026-12-01 — Xác minh provider trên bản dựng AOSP lab

- **Phạm vi.** Image Cuttlefish userdebug dùng AIDL Virtual Camera upstream.
- **Quyết định.** Dùng cấu hình Soong và init của AOSP. Thêm chế độ kiểm tra provider cho công cụ Camera2 hiện có để thu trạng thái Binder, dump dịch vụ, thông tin thiết bị và kết quả YUV/JPEG theo ID riêng.
- **Lý do.** Pixel đúng tại consumer chỉ xác minh nguồn được mở. Kết quả HAL còn cần bằng chứng provider và ánh xạ ID từ bản dựng lab.
- **Phương án khác.** Tự tạo HAL hoặc sửa service upstream sẽ tăng phạm vi tích hợp và kiểm thử.
- **Bằng chứng.** [Quy trình lab](CAMERA_HAL_INJECTION.md), [công cụ thu log](../tools/check_camera_lab.py) và [init upstream](https://android.googlesource.com/platform/frameworks/av/+/e2f098935447ca4945946de5cb69db843fe3f003/services/camera/virtualcamera/virtual_camera.hal.rc). Chưa có artifact hoặc log runtime HAL.

## 2026-12-01 — Vòng đời Camera2 tại consumer Android

- **Phạm vi.** Tạm dừng và tiếp tục yêu cầu YUV, chuyển camera sau–trước–sau và thử camera còn khả dụng sau khi phát hiện một hướng bị tắt.
- **Quyết định.** Dùng `onReady` để chờ xử lý xong yêu cầu cũ và timestamp của `onCaptureStarted` để nhận diện khung phát sinh sau khi chạy lại. Chờ `onClosed` trước khi mở camera tiếp theo.
- **Lý do.** Việc gọi API thành công hoặc còn thấy khung trong hàng đợi chưa đủ để xác minh luồng mới hoạt động.
- **Phương án khác.** Chờ theo thời gian cố định phụ thuộc tải của AVD và có thể đọc nhầm khung cũ.
- **Bằng chứng.** [Camera2 fixture](../android/test-support/src/main/java/org/acit/CameraFixture.kt) và [workflow](../.github/workflows/verification.yml). Kiểm thử runtime chờ CI.

## 2026-12-01 — Kiểm tra backpressure khi có hai đầu ra

- **Phạm vi.** Phát đồng thời tới preview và consumer đồng bộ trên Android và iOS.
- **Quyết định.** Giữ cờ preview Android cho đến khi callback giao diện hoàn tất. Thêm bài kiểm thử giữ callback Android và trì hoãn đọc stream preview iOS, đồng thời kiểm tra sequence, timestamp và số khung preview bị bỏ.
- **Lý do.** Cần xác minh consumer tiếp tục nhận khung theo thứ tự khi giao diện xử lý chậm.
- **Phương án khác.** Chạy hai phiên riêng chỉ kiểm tra từng đầu ra và không tạo tải giữa hai đầu ra của cùng producer.
- **Bằng chứng.** [Kiểm thử Android](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [kiểm thử iOS](../ios/ACITTests/PlaybackTests.swift) và [hợp đồng đầu ra](CAMERA_INJECTION.md). Kết quả runtime chờ CI.

## 2026-12-01 — Ghi trạng thái pin và nhiệt trong soak

- **Phạm vi.** Báo cáo hiệu năng của instrumentation Android và XCTest iOS.
- **Quyết định.** Ghi trạng thái nhiệt đầu, cuối và tại checkpoint. Ghi pin và trạng thái sạc quanh khoảng phát liên tục khi SDK cung cấp dữ liệu.
- **Lý do.** Cần giữ bối cảnh pin và nhiệt của cùng phiên đã đo. Các API công khai cho phép thu số liệu mà không thay đổi cấu hình hệ thống.
- **Phương án khác.** Đo năng lượng quy cho tiến trình bằng thiết bị ngoài hoặc công cụ profiling chuyên dụng vẫn cần thiết khi cần số liệu ở mức đó.
- **Bằng chứng.** [Hướng dẫn benchmark](BENCHMARK.md#continuous-playback-and-restart), [Android instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackSoak.kt) và [iOS XCTest](../ios/ACITTests/PlaybackSoakTests.swift). Kết quả runtime chờ CI.

## 2026-12-01 — Xác minh nội dung Camera1 và CameraX

- **Phạm vi.** Callback NV21 của Camera1, YUV ImageAnalysis của CameraX và ảnh JPEG do hai API trả về.
- **Quyết định.** Đọc cả ba thành phần YUV đúng theo layout và dùng BitmapFactory chung để xác minh JPEG. Kiểm tra màu đỏ ở tâm cho cả hai đầu ra trên fixture rear AVD.
- **Lý do.** Luma hoặc header JPEG riêng lẻ không xác minh được camera đã trả đúng nội dung fixture.
- **Phương án khác.** Thêm bộ giải mã ngoài sẽ làm tăng phụ thuộc trong khi SDK hỗ trợ JPEG hiện dùng.
- **Bằng chứng.** [Mô tả test](CAMERA_API_HOOKING.md), [kiểm tra JPEG](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraStill.kt) và [workflow](../.github/workflows/verification.yml). Runtime chờ CI.

## 2026-12-01 — Xác minh Android với page size 16 KB

- **Phạm vi.** APK phát hành unsigned, APK debug và runtime playback trên API 35 x86_64.
- **Quyết định.** Kiểm tra mọi thư viện ELF trong APK playback, lưu SHA-256 của APK, và chạy instrumentation trên image Android 15 16 KB. Xác nhận `getconf PAGE_SIZE` trả về `16384` trước khi cài và chạy test.
- **Lý do.** Kiểm tra APK và linker phát hiện lỗi đóng gói. Chạy trên kernel 16 KB mới có thể phát hiện giả định về kích thước trang trong JNI và playback.
- **Phương án khác.** Chỉ chạy kiểm tra tĩnh hoặc chờ thiết bị arm64 sẽ để trống xác minh runtime x86_64 trên CI.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [ma trận hỗ trợ](COMPATIBILITY.md) và [hướng dẫn Android 16 KB](https://developer.android.com/guide/practices/page-sizes). Runtime chờ CI.

## 2026-12-01 — Kiểm tra Camera2 sau khi mất kết nối

- **Phạm vi.** Một luồng Camera2 đang chạy trong APK kiểm thử độc lập.
- **Quyết định.** Mở lần thứ hai cùng camera ID từ ứng dụng kiểm thử, chờ `onDisconnected`, đóng hai lượt mở rồi xác minh lại YUV và JPEG trên đúng ID đó.
- **Lý do.** CameraManager công bố hành vi mất kết nối khi cùng ứng dụng mở lại ID. Cách này tạo lỗi thật ở mức API trên AVD có fixture.
- **Phương án khác.** Mô phỏng callback chỉ kiểm tra xử lý nội bộ. Rút camera vật lý cần thiết bị ngoài.
- **Bằng chứng.** [Camera2 fixture](../android/test-support/src/main/java/org/acit/CameraFixture.kt), [workflow](../.github/workflows/verification.yml) và [CameraManager](https://developer.android.com/reference/android/hardware/camera2/CameraManager). Runtime chờ CI.

## 2026-12-01 — Khôi phục cấu hình khi Android tạo lại activity

- **Phạm vi.** Nguồn media và cấu hình playback ở màn hình điều khiển Android.
- **Quyết định.** Dùng saved instance state của Android để khôi phục URI, backend, đầu ra và phép biến đổi. Phiên cũ dừng khi activity mất foreground. Người dùng bấm Start để mở phiên mới.
- **Lý do.** Xoay màn hình hoặc thay đổi cấu hình có thể tạo lại activity. Giữ thông số giúp người dùng tiếp tục thử nghiệm đến cùng đầu ra.
- **Phương án khác.** Lưu dài hạn trong preferences sẽ thay đổi hành vi giữa các lần mở ứng dụng.
- **Bằng chứng.** [Activity](../android/app/src/main/java/org/acit/MainActivity.kt), [instrumentation](../android/app/src/androidTest/java/org/acit/ActivityFixture.kt) và [hướng dẫn](USER_GUIDE.md). Runtime chờ CI.

## 2026-12-01 — Build CI cho iPhone/iPad arm64

- **Phạm vi.** Ứng dụng iOS và XCTest trên SDK thiết bị.
- **Quyết định.** Dùng `build-for-testing` với `iphoneos` và generic iOS, kiểm tra kiến trúc và nền tảng Mach-O của hai executable, rồi lưu bundle unsigned cùng checksum.
- **Lý do.** Simulator và thiết bị dùng SDK và điều kiện biên dịch khác nhau, kể cả khi executable cùng dùng arm64.
- **Phương án khác.** Build đã ký cần provisioning và thiết bị để đạt nghiệm thu cài đặt và runtime.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [hướng dẫn build](BUILD.md#ios) và [Xcode](https://developer.apple.com/library/archive/technotes/tn2339/_index.html). Kết quả build chờ CI.

## 2026-12-01 — Consumer playback Android ở tiến trình riêng

- **Phạm vi.** Xác minh đầu ra AVC của playback qua IPC trong APK debug.
- **Quyết định.** Dùng Binder Messenger cho metadata và `SharedMemory` cho dữ liệu RGBA. Mỗi khung chờ phản hồi consumer trước khi ghi đè slot. Mapping consumer chỉ đọc và service debug không export.
- **Lý do.** Cần xác minh pixel và timestamp tại PID riêng. Một slot giới hạn bộ nhớ và giữ thứ tự khi consumer xử lý chậm.
- **Phương án khác.** Gửi mỗi khung trực tiếp qua Binder sẽ đưa dữ liệu ảnh vào buffer giao dịch. Dùng nhiều slot sẽ cần thêm giao thức quản lý quyền sở hữu.
- **Bằng chứng.** [Service debug](../android/test-support/src/debug/java/org/acit/FrameConsumerService.kt), [instrumentation](../android/app/src/androidTest/java/org/acit/ProcessPlaybackFixture.kt), [kết quả CI](https://github.com/defu2005/ACIT/actions/runs/46520480654/job/142207568899) và [SharedMemory](https://developer.android.com/reference/android/os/SharedMemory).

## 2026-12-01 — Xác minh EOF và lặp video trên iOS

- **Phạm vi.** Consumer RGBA của luồng AVAssetReader.
- **Quyết định.** Dùng lại fixture AVC đỏ–xanh từ Android. Kiểm tra 12 khung theo sequence, màu và timestamp, rồi kiểm tra khung thứ 13 khi bật lặp.
- **Lý do.** Video một màu không phân biệt được việc tiếp tục đọc đúng PTS với việc lặp lại cùng một khung. Kiểm tra tại consumer cũng xác minh đồng hồ đầu ra đi tiếp khi nguồn quay lại đầu.
- **Phương án khác.** Tạo fixture riêng trên iOS sẽ làm hai bài kiểm thử phụ thuộc vào hai file khác nhau.
- **Bằng chứng.** [XCTest](../ios/ACITTests/PlaybackTests.swift) và [nguồn fixture](CODE_PROVENANCE.md). Runtime chờ CI.

## 2026-12-01 — Quay AVC trực tiếp bằng Camera2

- **Phạm vi.** Quay video từ camera sau trên APK kiểm thử độc lập.
- **Quyết định.** Dùng `TEMPLATE_RECORD` và surface của MediaRecorder. Đợi timestamp camera tiến đủ khoảng cần thiết rồi chờ drain và giải mã file để kiểm tra kích thước, thời lượng và pixel.
- **Lý do.** Kết quả CameraX không xác minh đường ghi hình của consumer Camera2. MediaRecorder cung cấp mã hóa H.264 qua SDK.
- **Phương án khác.** Dùng MediaCodec và MediaMuxer trực tiếp cần tự điều phối thêm việc mã hóa và hoàn tất file cho bài kiểm thử.
- **Bằng chứng.** [Probe Camera2](../android/camera-test/src/androidTest/java/org/acit/cameratest/Camera2Recording.kt), [đọc lại MP4](../android/camera-test/src/androidTest/java/org/acit/cameratest/RecordedVideo.kt) và [workflow](../.github/workflows/verification.yml). Runtime chờ CI.

## 2026-12-01 — Sửa bước xác minh artifact iOS arm64

- **Phạm vi.** Cập nhật mục build CI cho iPhone/iPad arm64.
- **Quyết định.** Dùng `lipo -archs` với đường dẫn executable và lưu kết quả kiến trúc. Kiểm tra nền tảng bằng `vtool` trên slice arm64 của app, XCTest và debug dylib nếu Xcode tạo file này.
- **Lý do.** Xcode đã link app và XCTest trên `iphoneos`, nhưng lời gọi trước khiến `lipo` đọc đường dẫn như tên kiến trúc và dừng trước khi tạo archive.
- **Phương án khác.** Đổi thứ tự đối số của `-verify_arch` sẽ giữ kiểm tra, còn `-archs` cung cấp log kiến trúc để đối chiếu.
- **Bằng chứng.** [Job đầu tiên](https://github.com/defu2005/ACIT/actions/runs/46519797900/job/142205151657), [workflow](../.github/workflows/verification.yml) và [tài liệu lipo](https://developer.apple.com/documentation/apple-silicon/building-a-universal-macos-binary).

## 2026-12-01 — Báo lỗi nguồn PNG và MP4 hỏng trên Android

- **Phạm vi.** Mở media trên luồng playback và khởi chạy phiên mới sau lỗi.
- **Quyết định.** Báo lỗi riêng cho ImageDecoder khi không đọc được ảnh và khi cả hai đường mở video thất bại. Giữ nguyên ngoại lệ gốc trong cause. Instrumentation thử file có MIME đúng và dữ liệu hỏng rồi mở lại PNG và AVC hợp lệ.
- **Lý do.** Thông báo của SDK phụ thuộc phiên bản. Người dùng cần biết loại nguồn nào bị từ chối và có thể thử lại.
- **Phương án khác.** Chỉ kiểm tra MIME sẽ bỏ qua dữ liệu hỏng. Kiểm tra trực tiếp decoder sẽ không xác minh callback kết thúc của phiên playback.
- **Bằng chứng.** [Nguồn playback](../android/app/src/main/java/org/acit/FrameSource.kt), [instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt) và [ImageDecoder](https://developer.android.com/reference/android/graphics/ImageDecoder). Runtime chờ CI.

## 2026-12-01 — Kiểm tra tham số JNI trước khi gọi JVM

- **Phạm vi.** JNI submit RGBA và chuyển đổi YUV trên Android.
- **Quyết định.** Từ chối buffer và consumer null tại biên JNI. Chạy bài smoke test JVM trước AVD trong CI để kiểm tra khai báo Kotlin và các trường hợp buffer sai.
- **Lý do.** JNI yêu cầu đối tượng buffer khác null. Bài kiểm thử JVM phát hiện lỗi hợp đồng API và truyền ngoại lệ mà không cần KVM.
- **Phương án khác.** Chỉ dựa vào kiểu Kotlin sẽ bỏ sót caller từ JVM có thể truyền null.
- **Bằng chứng.** [Smoke test](../tests/NativeJniSmoke.java) đạt với JDK 21 và Kotlin 2.1.20 trên WSL. SHA-256 bản compiler do JetBrains phát hành là `a118197b0de55ffab2bc8d5cd03a5e39033cfb53383d6931bc761dec0784891a`. [JNI spec](https://docs.oracle.com/en/java/javase/26/docs/specs/jni/functions.html) · [Kotlin release](https://github.com/JetBrains/kotlin/releases/tag/v2.1.20)

## 2026-12-01 — Bỏ bản sao RGBA trung gian trong playback Android

- **Phạm vi.** Khung RGBA do Canvas render trước khi gửi tới consumer JNI.
- **Quyết định.** Khóa vùng pixel Bitmap bằng Android NDK trong suốt callback đồng bộ, rồi mở khóa và chuyển tiếp ngoại lệ callback nếu có. Giữ đường ByteBuffer cho caller hiện tại.
- **Lý do.** Bitmap đã chứa dữ liệu đầu ra nên buffer trực tiếp trung gian tạo thêm bản sao toàn khung.
- **Phương án khác.** Tái sử dụng ByteBuffer vẫn cần copy mỗi khung. Preview bất đồng bộ tiếp tục dùng bitmap riêng để giữ pixel qua vòng đời callback.
- **Bằng chứng.** [JNI bridge](../android/app/src/main/cpp/bridge.cpp), [instrumentation](../android/app/src/androidTest/java/org/acit/FrameDeliveryInstrumentation.kt) và [NDK Bitmap](https://developer.android.com/ndk/reference/group/bitmap). Chưa có kết quả benchmark cho đường mới.

## 2026-12-01 — Đo chi phí chuyển Bitmap trong cùng tiến trình

- **Phạm vi.** So sánh đường sao chép ByteBuffer và đường mượn Bitmap của JNI Android tại 720p và 1080p.
- **Quyết định.** Đo 60 cặp sau warmup, luân phiên thứ tự chạy, dùng cùng Bitmap, phiên native và consumer. Báo p50 và p95 cho từng đường.
- **Lý do.** Đo cùng runner giảm ảnh hưởng của tải khác nhau giữa các lượt CI. Tách thời gian submit giúp đo bản sao vừa bỏ khỏi đường render.
- **Phương án khác.** So FPS giữa hai commit có thể bị chi phối bởi pacing hoặc tải máy ảo.
- **Bằng chứng.** [Benchmark Kotlin](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt) và [phương pháp đo](BENCHMARK.md). Kết quả chờ CI.

## 2026-12-01 — Xác minh checkpoint soak trong CI

- **Phạm vi.** Soak headless 720p/30 trên Android AVD và iOS Simulator.
- **Quyết định.** Chạy liên tục 65 giây trong CI và yêu cầu log có ít nhất một checkpoint CPU, bộ nhớ và nhiệt. Giữ thời lượng cục bộ có thể cấu hình tới 24 giờ.
- **Lý do.** Mốc checkpoint là 60 giây. Bài 8 giây đã đạt nhưng chưa thực thi đoạn lấy mẫu định kỳ.
- **Phương án khác.** Hạ chu kỳ lấy mẫu sẽ chạy được nhiều checkpoint nhanh hơn nhưng thay đổi phép đo dài hạn.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [hướng dẫn soak](BENCHMARK.md#continuous-playback-and-restart) và [cách Xcode truyền biến](https://developer.apple.com/documentation/xcode-release-notes/xcode-13-release-notes). Runtime chờ CI.

## 2026-12-01 — Quay AVC bằng API Camera1

- **Phạm vi.** Đầu ra file của consumer Camera1 trong APK kiểm thử độc lập.
- **Quyết định.** Mở Camera1 cho preview rồi chuyển camera cho MediaRecorder. Dùng cấu hình kích thước được camera công bố, ghi H.264 không kèm audio và dùng lại bài kiểm tra giải mã MP4.
- **Lý do.** Kết quả quay của Camera2 và CameraX chưa bao phủ đường Camera1.
- **Phương án khác.** Tự mã hóa callback NV21 sẽ kiểm tra đường chuyển đổi và codec riêng thay vì đường ghi video do Camera1 hỗ trợ.
- **Bằng chứng.** [Probe Camera1](../android/camera-test/src/androidTest/java/org/acit/cameratest/LegacyCameraRecording.kt) và [workflow](../.github/workflows/verification.yml). Runtime chờ CI.

## 2026-12-01 — Chụp JPEG qua camera2ndk

- **Phạm vi.** Đầu ra ảnh tĩnh của consumer NDK trong APK kiểm thử.
- **Quyết định.** Chọn kích thước JPEG do metadata công bố và dùng AImageReader riêng với `TEMPLATE_STILL_CAPTURE`. Kiểm tra timestamp và layout native rồi chuyển JPEG qua JNI để đối chiếu kích thước và pixel khi giải mã.
- **Lý do.** Kết quả YUV chỉ chứng minh luồng phân tích. Ảnh tĩnh cần request riêng và bằng chứng nội dung từ đúng đầu ra camera.
- **Phương án khác.** Mã hóa JPEG từ YUV sẽ kiểm tra bộ mã hóa ứng dụng và bỏ qua đầu ra JPEG do camera cấu hình.
- **Bằng chứng.** [camera2ndk probe](../android/camera-test/src/main/cpp/ndk_camera.cpp) và [hợp đồng JNI](../android/camera-test/src/main/java/org/acit/cameratest/NativeCamera.kt). Đã kiểm tra descriptor Kotlin bằng `javap`. Runtime chờ CI.

## 2026-12-01 — Đối chiếu camera gốc sau bài HAL

- **Phạm vi.** Thu bằng chứng trên image AOSP/Cuttlefish đã có virtual provider.
- **Quyết định.** Cho phép chỉ định một camera gốc khác ID. Xác minh nó thuộc provider khác trong dump và chụp YUV/JPEG sau phiên kiểm tra camera ảo, lưu hai log riêng.
- **Lý do.** Kiểm thử riêng camera ảo chưa chứng minh camera gốc còn khả dụng sau khi dùng provider.
- **Phương án khác.** Chỉ liệt kê ID không xác minh được mở thiết bị và nhận dữ liệu.
- **Bằng chứng.** [Công cụ lab](../tools/check_camera_lab.py) và [kiểm thử host](../tests/camera_lab_test.py) đạt với phản hồi ADB mô phỏng. Kết quả runtime HAL vẫn cần image lab.

## 2026-12-01 — Xác minh phạm vi APK Android khi đóng gói

- **Phạm vi.** APK playback debug và release, cùng dependency graph của các module Android.
- **Quyết định.** Đọc manifest từ APK bằng `apkanalyzer`, kiểm tra consumer chỉ nằm trong debug và release giữ đúng package, cờ debuggable và quyền media. Lưu thêm graph runtime release và instrumentation để phát hiện module không resolve.
- **Lý do.** Manifest và cấu hình Gradle trong source có thể thay đổi sau khi merge; APK build là bằng chứng dùng để kiểm tra biến thể phát hành.
- **Phương án khác.** Chỉ grep manifest source sẽ bỏ qua manifest do thư viện hoặc plugin tạo ra.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml) và [APK Analyzer](https://developer.android.com/tools/apkanalyzer). CI xác nhận manifest gói debug và release tại `621d407`. [Kết quả](TEST_REPORT.md#hosted-verification)

## 2026-12-01 — Ghi MP4 qua phiên camera2ndk

- **Phạm vi.** Đầu ra video của consumer NDK trong APK kiểm thử.
- **Quyết định.** Dùng surface đầu vào của MediaRecorder làm một target của `TEMPLATE_RECORD`. Kiểm tra timestamp từ một AImageReader YUV trong cùng phiên rồi giải mã MP4 để đối chiếu hình ảnh.
- **Lý do.** Phiên native điều khiển camera, dùng được kích thước video mà camera công bố và có bằng chứng từ cả timestamp lẫn file thực tế.
- **Phương án khác.** Chép YUV sang codec sẽ thêm một đường sao chép và chuyển định dạng riêng vào bài kiểm tra ghi hình.
- **Bằng chứng.** [Phiên native](../android/camera-test/src/main/cpp/ndk_camera.cpp), [bài kiểm thử ghi và đọc MP4](../android/camera-test/src/androidTest/java/org/acit/cameratest/NdkRecording.kt) và [MediaRecorder](https://developer.android.com/reference/android/media/MediaRecorder#setInputSurface(android.view.Surface)). Camera sau đạt trên AVD API 35 tại `621d407`. [Kết quả](TEST_REPORT.md#hosted-verification)

## 2026-12-01 — Đọc pixel trực tiếp từ preview NDK

- **Phạm vi.** Đầu ra preview của consumer NDK ở Activity kiểm thử độc lập.
- **Quyết định.** Dùng `SurfaceView` hiện có và kích thước camera công bố để mở phiên preview native. Trong khi camera chạy, PixelCopy lấy pixel từ surface hiển thị. Dùng chung vòng đời phiên native cho preview, YUV/JPEG và ghi MP4.
- **Lý do.** Callback YUV xác nhận dữ liệu phân tích. Đọc surface xác minh đường hiển thị nhận frame từ chính phiên native.
- **Phương án khác.** Tự dựng preview từ YUV sẽ đưa thêm bước chuyển đổi và vẽ của ứng dụng vào bài kiểm tra.
- **Bằng chứng.** [Probe preview](../android/camera-test/src/androidTest/java/org/acit/cameratest/NdkPreview.kt), [phiên native](../android/camera-test/src/main/cpp/ndk_camera.cpp) và [PixelCopy](https://developer.android.com/reference/android/view/PixelCopy). Cả hai camera đạt trên AVD API 35 tại `621d407`. [Kết quả](TEST_REPORT.md#hosted-verification)

## 2026-12-01 — Gửi bitmap tổng hợp trực tiếp khi không có phép biến đổi

- **Phạm vi.** Đường phát mẫu tổng hợp Android ở đúng kích thước đầu ra.
- **Quyết định.** Gửi bitmap RGBA do nguồn tổng hợp sở hữu vào callback JNI đồng bộ. Dùng Canvas cho media, xoay hoặc lật. Callback dùng row stride của bitmap thực tế đã gửi.
- **Lý do.** Nguồn tổng hợp đã tạo đủ pixel ở kích thước đã chọn. Bỏ bước xóa và vẽ toàn khung loại một bitmap phụ khỏi phiên đo hiệu năng.
- **Phương án khác.** Giữ đường Canvas chung giữ được một cách dựng hình nhưng lặp lại công việc cho phép biến đổi đồng nhất.
- **Bằng chứng.** [Playback](../android/app/src/main/java/org/acit/Playback.kt), [kiểm tra pixel gốc và pixel lật](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt) và [mốc đo trước thay đổi](BENCHMARK.md#mobile-playback-diagnostics). Số đo sau thay đổi chờ CI.

## 2026-12-01 — Đối chiếu ID camera của ứng dụng với ID provider AOSP

- **Phạm vi.** Bài xác minh Camera2 trên thiết bị ảo đã cấu hình camera và có quyền sử dụng trong lab.
- **Quyết định.** Chọn camera bằng ID ứng dụng qua device context công khai. Kiểm tra một sự kiện CameraService mới có cùng PID consumer và đúng HAL ID sau khi đã xác minh pixel.
- **Lý do.** AOSP có thể ánh xạ ID cục bộ của ứng dụng. Danh sách camera đăng ký và kết quả pixel riêng lẻ chưa chứng minh được chúng thuộc cùng thiết bị.
- **Phương án khác.** Dùng lại cùng ID cho provider và consumer chỉ phù hợp với cấu hình không đổi ID.
- **Bằng chứng.** [Quy trình lab](CAMERA_HAL_INJECTION.md), [công cụ kiểm tra](../tools/check_camera_lab.py), [kiểm thử host](../tests/camera_lab_test.py). Phiên hiện tại chưa mở được KVM bằng tài khoản WSL và chưa xác minh runtime AOSP.

## 2026-12-01 — Đo đường phát AVC Android bằng fixture đúng kích thước

- **Phạm vi.** Đo đường giải mã 720p/30, 1080p/30 và 1080p/60 trên AVD hoặc thiết bị được cấp quyền.
- **Quyết định.** Sinh các clip AVC đỏ rồi xanh bằng FFmpeg. Đưa chúng vào APK instrumentation và dùng cùng phép đo callback với đường tổng hợp. Xác minh pixel sau giải mã và ghi tên codec. Khi codec không công bố khả năng cho một cấu hình, ghi rõ trạng thái.
- **Lý do.** Kích thước và nhịp khung của video nguồn tác động trực tiếp đến chi phí giải mã và chuyển định dạng.
- **Phương án khác.** Phóng fixture AVC nhỏ lên 1080p đo được chi phí vẽ nhưng không đo được giải mã 1080p.
- **Bằng chứng.** [Generator](../tools/generate_avc_benchmark.sh), [benchmark](BENCHMARK.md#android-avc-playback). FFprobe xác nhận đủ ba cấu hình; số đo Android chờ CI.

## 2026-12-01 — Dùng cùng nguồn fixture AVC trên iOS

- **Phạm vi.** Đo hiệu năng AVAssetReader và đầu ra RGBA trên Simulator hoặc iOS đã cấp quyền kiểm thử.
- **Quyết định.** Tái sử dụng generator FFmpeg của Android, đưa clip vào bundle XCTest và dùng lại phép đo callback tổng hợp của iOS. CI yêu cầu đủ ba dòng đo và lưu checksum của clip.
- **Lý do.** Hai nền tảng có cùng nội dung, kích thước và tốc độ video nguồn. Số đo phản ánh từng pipeline phát và môi trường tương ứng.
- **Phương án khác.** Sinh clip bằng AVAssetWriter trong XCTest sẽ cần một bộ tham số mã hóa riêng và khó đối chiếu fixture giữa hai nền tảng.
- **Bằng chứng.** [XCTest](../ios/ACITTests/PlaybackBenchmarkTests.swift), [workflow](../.github/workflows/verification.yml) và [lệnh tái lập](BENCHMARK.md#ios-avc-playback). Runtime iOS chờ CI.

## 2026-12-01 — Chỉ vẽ lại các hàng thay đổi của mẫu tổng hợp Android

- **Phạm vi.** Nguồn thanh màu tổng hợp và nhãn số khung.
- **Quyết định.** Khởi tạo phần tĩnh một lần trên bitmap hiện có. Mỗi khung phục hồi các hàng phía sau nhãn động và mép dải có khử răng cưa rồi vẽ nhãn tiếp theo.
- **Lý do.** Các thanh phía trên giữ nguyên qua các khung. Giới hạn vùng ghi giảm lượng pixel cần vẽ và giữ số thứ tự thay đổi trong mỗi ảnh.
- **Phương án khác.** Lưu bitmap nền riêng rồi chép trở lại mỗi khung sẽ dùng thêm một bitmap và truyền lại dữ liệu tĩnh.
- **Bằng chứng.** [Nguồn mẫu](../android/app/src/main/java/org/acit/FrameSource.kt), [probe nhãn và lật ảnh](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [benchmark](BENCHMARK.md#mobile-playback-diagnostics). Số đo sau thay đổi chờ CI.

## 2026-12-01 — Gửi trực tiếp bitmap AVC cùng kích thước đầu ra

- **Phạm vi.** Đầu ra giải mã tuần tự Android đã chuyển thành RGBA với libyuv.
- **Quyết định.** Nguồn tổng hợp và bộ giải mã tuần tự khai báo bitmap phần mềm sRGB đục. Chuyển bitmap đó trực tiếp vào callback đồng bộ nếu khớp kích thước và không xoay hoặc lật. Cấp vùng làm việc Canvas khi cần biến đổi, phối ảnh hoặc dùng decoder tương thích.
- **Lý do.** Bitmap màu đã có đủ pixel cho đầu ra. Bỏ lượt đọc và ghi đầy đủ qua Canvas giảm công việc ở 720p và 1080p.
- **Phương án khác.** Gửi YUV đầu ra codec thẳng vào consumer sẽ thay đổi hợp đồng RGBA hiện tại và yêu cầu thêm quy tắc sở hữu buffer codec.
- **Bằng chứng.** [Playback](../android/app/src/main/java/org/acit/Playback.kt), [đối chiếu pixel AVC ở kích thước gốc](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt) và [benchmark AVC](BENCHMARK.md#android-avc-playback). Runtime sau thay đổi chờ CI.

## 2026-12-01 — Tách thời gian lấy khung và dựng bitmap trong benchmark

- **Phạm vi.** Benchmark phát Android và iOS.
- **Quyết định.** Dùng mốc đơn điệu quanh lấy khung và chuẩn bị bitmap, rồi lưu p95 của 60 khung đã kiểm tra. Chỉ bật thu số đo khi benchmark yêu cầu.
- **Lý do.** Số FPS và thời gian khởi động riêng lẻ chưa xác định được khâu chiếm thời gian, đặc biệt với AVC trên Simulator.
- **Phương án khác.** Chỉ đo riêng decoder sẽ bỏ qua chi phí chuyển pixel và dựng ảnh trong đường phát thực tế.
- **Bằng chứng.** [Benchmark Android](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt), [benchmark iOS](../ios/ACITTests/PlaybackBenchmarkTests.swift) và [kết quả AVC trước khi tách số đo](BENCHMARK.md#first-hosted-avc-results).

## 2026-12-01 — Tái sử dụng bitmap đã dựng cho ảnh tĩnh iOS

- **Phạm vi.** Phiên phát ảnh tĩnh với cấu hình đầu ra cố định.
- **Quyết định.** Dựng ảnh vào buffer RGBA ở khung đầu tiên rồi dùng lại chính buffer đó ở các khung sau. Native session vẫn cấp timestamp và số thứ tự mới cho từng lần gửi.
- **Lý do.** Ảnh nguồn và phép biến đổi giữ nguyên trong một phiên. Dựng lại bằng Core Image cho mỗi khung tốn công việc mà không đổi dữ liệu.
- **Phương án khác.** Giữ thêm một buffer cache riêng sẽ tăng bộ nhớ, trong khi vùng RGBA đã có thuộc riêng phiên hiện tại.
- **Bằng chứng.** [Playback](../ios/ACIT/Playback.swift), [XCTest đối chiếu dữ liệu fit/fill qua hai khung](../ios/ACITTests/PlaybackTests.swift). Runtime chờ CI.

## 2026-12-01 — Tái sử dụng bitmap khi iOS giữ nguyên mẫu video

- **Phạm vi.** Nguồn ảnh tĩnh và video mà một mẫu đầu vào có thể phục vụ nhiều khung đầu ra.
- **Quyết định.** Nguồn video giữ CIImage của mẫu hiện tại đến khi timestamp yêu cầu chuyển sang mẫu kế tiếp. Playback dùng lại bitmap đã dựng khi nguồn trả đúng đối tượng ảnh cũ. Timestamp và số thứ tự đầu ra tiếp tục tăng theo nhịp đã chọn.
- **Lý do.** Video 15 FPS phát ở 30 FPS lặp ảnh giữa hai timestamp nguồn. Dựng lại mỗi lần lặp tốn chi phí Core Image dù nội dung và phép biến đổi giữ nguyên.
- **Phương án khác.** So sánh byte của từng khung đã dựng vẫn phải dựng ảnh trước khi biết khung lặp.
- **Bằng chứng.** [Nguồn video](../ios/ACIT/FrameSource.swift), [XCTest 15 FPS đến đầu ra 30 FPS](../ios/ACITTests/PlaybackTests.swift), [CI Simulator thành công ở `7aa3877`](https://github.com/defu2005/ACIT/actions/runs/46533217186/job/142252301049).

## 2026-12-01 — Kiểm tra pause/resume tại consumer iOS

- **Phạm vi.** Vòng đời phiên phát mẫu tổng hợp iOS.
- **Quyết định.** Bài XCTest yêu cầu consumer dừng nhận khung trong khoảng tạm dừng và tiếp tục kiểm tra pixel, sequence và timestamp sau khi phát lại.
- **Lý do.** Kiểm tra thay đổi trạng thái giao diện chưa đủ để phát hiện callback lọt qua lúc tạm dừng hoặc đồng hồ media bị lệch sau khi phát lại.
- **Phương án khác.** Kiểm thử riêng native session chỉ bao phủ bộ đếm C++ và không đi qua vòng lặp Swift.
- **Bằng chứng.** [XCTest](../ios/ACITTests/PlaybackTests.swift). Runtime chờ CI.

## 2026-12-01 — Đo cấu hình Core Image phần mềm trên Simulator

- **Phạm vi.** Benchmark AVC 1080p/30 trên iOS Simulator.
- **Quyết định.** Dùng thêm một CIContext yêu cầu dựng bằng phần mềm trong XCTest, với cùng clip, kích thước, timestamp và kiểm tra pixel như đường mặc định. Lưu kết quả riêng trong CI.
- **Lý do.** p95 dựng bitmap ở hai cấu hình 1080p vượt một giây trong khi p95 lấy khung khoảng một mili giây. So sánh trên cùng runner giúp đánh giá ảnh hưởng của lựa chọn renderer.
- **Phương án khác.** Đổi renderer cho toàn bộ ứng dụng ngay sẽ làm thay đổi hành vi trên thiết bị khi chưa có số đo.
- **Bằng chứng.** [Số đo iOS trước so sánh](https://github.com/defu2005/ACIT/actions/runs/46531926964/job/142247799035), [XCTest](../ios/ACITTests/PlaybackBenchmarkTests.swift), [tùy chọn Core Image](https://developer.apple.com/documentation/coreimage/cicontextoption/usesoftwarerenderer).

## 2026-12-01 — Cấp 4 GB RAM cho AVD kiểm thử 16 KB

- **Phạm vi.** AVD API 35 dùng trang bộ nhớ 16 KB trong GitHub Actions.
- **Quyết định.** Ghi đè RAM lên 4096 MB ở bước khởi động riêng của guest 16 KB và lưu `/proc/meminfo` trước bài kiểm tra. Giữ các điều kiện nghiệm thu kích thước trang và IPC.
- **Lý do.** Guest 2560 MB hết bộ nhớ và dừng tiến trình đã bind của bài kiểm tra, đồng thời dừng nhiều tiến trình hệ thống khác.
- **Phương án khác.** Chạy lại cùng cấu hình chỉ xử lý triệu chứng và không giải quyết giới hạn RAM đã quan sát.
- **Bằng chứng.** [Artifact thất bại](https://github.com/defu2005/ACIT/actions/runs/46531926964/artifacts/15431754579), [kết quả IPC và trang 16384 byte khi cấp 4096 MB](https://github.com/defu2005/ACIT/actions/runs/46534204213/artifacts/15433767528), [tùy chọn RAM](https://developer.android.com/studio/run/emulator-commandline).

## 2026-12-01 — Đo thời gian gián đoạn và tách tài nguyên của phiên soak

- **Phạm vi.** Kiểm thử truyền khung liên tục trên Android và iOS.
- **Quyết định.** Ghi khoảng cách lớn nhất giữa hai callback liên tiếp. Đọc CPU và bộ nhớ lần cuối sau khi đóng phiên liên tục, trước ba lượt đo thời gian khởi động lại.
- **Lý do.** FPS trung bình có thể che một khoảng gián đoạn dài. Lấy mẫu trước restart tránh gộp chi phí của ba phiên mới vào phiên soak.
- **Phương án khác.** Lưu thời gian từng callback suốt 24 giờ làm tăng lượng dữ liệu và tác động lên phép đo.
- **Bằng chứng.** [Android](../android/app/src/androidTest/java/org/acit/PlaybackSoak.kt), [iOS](../ios/ACITTests/PlaybackSoakTests.swift), [hướng dẫn đo](BENCHMARK.md#continuous-playback-and-restart).

## 2026-12-01 — Kiểm tra thứ tự PTS theo từng mẫu giải mã Android

- **Phạm vi.** Đường giải mã MediaCodec tuần tự.
- **Quyết định.** Kiểm tra PTS với mẫu ngay trước đó, cho phép PTS trùng và đặt lại khi tua về đầu. Phép trừ PTS tương đối phát hiện giá trị tràn.
- **Lý do.** Chỉ so với PTS đầu phiên bỏ sót bước lùi giữa phiên và có thể chọn sai khung khi phát.
- **Phương án khác.** Giữ hàng đợi để sắp xếp lại mẫu sẽ thêm bộ nhớ và độ trễ dù đường giải mã yêu cầu mẫu theo thứ tự phát.
- **Bằng chứng.** [ADR Android](ADR/0003-android-sequential-video.md), [probe hai phía của mốc đổi màu](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt).

## 2026-12-01 — Giữ mốc thời gian nguồn iOS ở dạng CMTime

- **Phạm vi.** Chọn mẫu video iOS, phát lại và xác định hết nguồn.
- **Quyết định.** Tạo thời điểm yêu cầu từ số thứ tự và FPS bằng CMTime. Chuẩn hóa PTS bằng CMTimeSubtract, sau đó so sánh bằng CMTimeCompare.
- **Lý do.** Đổi PTS tuyệt đối sang Double trước khi trừ có thể làm sai phép chọn tại biên nếu nguồn bắt đầu ở thời điểm khác 0.
- **Phương án khác.** Thêm dung sai vào phép so sánh Double có thể chọn mẫu sớm ở phía trước biên.
- **Bằng chứng.** [API Core Media](https://developer.apple.com/documentation/coremedia/cmtime-api), [nguồn video](../ios/ACIT/FrameSource.swift), [XCTest biên 400 ms, EOF và phát lặp đã đạt trên Simulator](https://github.com/defu2005/ACIT/actions/runs/46535462791/job/142260100505).

## 2026-12-01 — Dùng lại ảnh preview khi iOS phát lại cùng bitmap

- **Phạm vi.** Preview iOS cho ảnh tĩnh và mẫu video lặp giữa hai timestamp nguồn.
- **Quyết định.** Giữ một CGImage bất biến đã tạo cho bitmap hiện tại. Xóa tham chiếu cache khi phải dựng bitmap mới. Mỗi lần gửi vẫn tạo metadata preview mới và gọi consumer theo contract.
- **Lý do.** Dựng lại CGImage cho cùng bitmap sao chép đủ một khung RGBA mà không thay đổi nội dung hiển thị.
- **Phương án khác.** Giữ nhiều ảnh đã dựng theo timeline sẽ tốn thêm RAM và không cần cho trường hợp hai khung liên tiếp dùng cùng mẫu.
- **Bằng chứng.** [Playback](../ios/ACIT/Playback.swift), [XCTest kiểm tra cùng đối tượng ảnh và timestamp mới](../ios/ACITTests/PlaybackTests.swift). Runtime chờ CI.

## 2026-12-01 — Đo AVC iOS bằng định dạng đầu ra YUV hai mặt phẳng

- **Phạm vi.** So sánh BGRA và YUV video-range ở 1080p/30 trên cùng iOS Simulator.
- **Quyết định.** Yêu cầu định dạng YUV của AVAssetReader trong phép đo, kiểm tra pixel format thực tế, rồi dùng cùng pipeline Core Image để xuất sRGB RGBA. Thay phép so sánh renderer phần mềm trong CI định kỳ bằng phép đo này.
- **Lý do.** Apple khuyến nghị dùng định dạng gốc của bộ giải mã AVC để tránh chuyển đổi không cần thiết. Cần kiểm tra lợi ích đầu cuối và màu đầu ra trước khi đổi mặc định.
- **Phương án khác.** Tự chuyển YUV bằng một ma trận cố định có thể xử lý sai colorimetry hoặc dải giá trị của video.
- **Bằng chứng.** [Hướng dẫn AVAssetReader](https://developer.apple.com/documentation/AVFoundation/AVAssetReaderTrackOutput), [benchmark](BENCHMARK.md#ios-avc-playback), [XCTest](../ios/ACITTests/PlaybackBenchmarkTests.swift). Runtime chờ CI.

## 2026-12-01 — Thu bằng chứng soak Android trên máy chạy ADB

- **Phạm vi.** Lượt đo dài với APK kiểm thử đã cài trên thiết bị được chỉ định.
- **Quyết định.** Ghi thông tin môi trường trước phép đo, lưu output instrumentation và thu log checkpoint trực tiếp. Chỉ ghi tóm tắt khi instrumentation trả mã thành công và báo cáo đúng thời lượng yêu cầu.
- **Lý do.** Log dạng vòng của thiết bị có thể ghi đè checkpoint trong lượt chạy dài. Nếu ngắt kết nối, host vẫn giữ dữ liệu đã nhận.
- **Phương án khác.** Chỉ lấy logcat cuối lượt chạy không giữ chắc được checkpoint cũ.
- **Bằng chứng.** [Runner](../tools/run_android_soak.py), [hướng dẫn](BENCHMARK.md#continuous-playback-and-restart). Cần thiết bị để xác minh lượt chạy thực.

## 2026-12-01 — Xác minh pixel sau xoay 90° tại consumer Android

- **Phạm vi.** Phép xoay đầu ra của đường phát với mẫu thanh màu tổng hợp.
- **Quyết định.** Đọc màu ở đầu và cuối trục dọc sau xoay 90° theo chiều kim đồng hồ. Giữ kiểm tra timestamp, sequence và kích thước tại cùng consumer.
- **Lý do.** Thanh trắng và xanh dương ở hai mép nguồn phải xuất hiện ở trên và dưới ảnh đầu ra, cho phép kiểm tra cả chiều xoay lẫn vị trí sau scaling.
- **Phương án khác.** Fixture màu đồng nhất không phát hiện được ảnh quay sai chiều.
- **Bằng chứng.** [Instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [test plan](TEST_PLAN.md). Runtime chờ CI.

## 2026-12-01 — Kiểm tra thời lượng thực tế trước khi lưu kết quả soak

- **Phạm vi.** Runner thu bằng chứng soak Android và bộ kiểm tra Linux.
- **Quyết định.** Chỉ tạo tóm tắt khi có một mã instrumentation thành công, một báo cáo đúng thời lượng yêu cầu, ít nhất ba khung và thời gian đo đủ dài.
- **Lý do.** Kết quả rút ngắn hoặc kết thúc bằng lỗi không đủ làm bằng chứng nghiệm thu dù log chứa một dòng tóm tắt.
- **Phương án khác.** Chỉ dựa vào mã thoát của ADB sẽ bỏ qua trạng thái của instrumentation.
- **Bằng chứng.** [Kiểm thử hồi quy](../tests/android_soak_evidence_test.py) trong CTest.

## 2026-12-01 — Kiểm tra chiều xoay tại đầu ra RGBA iOS

- **Phạm vi.** Nhánh Core Image khi xoay nguồn tổng hợp iOS 90°.
- **Quyết định.** Đọc hai vị trí trong cùng callback để kiểm tra thanh trắng và xanh dương đã di chuyển từ hai mép ngang tới đầu và cuối trục dọc.
- **Lý do.** Kiểm tra transform C++ riêng chưa xác minh phép đổi hệ tọa độ và byte sau khi Core Image dựng ảnh.
- **Phương án khác.** Kiểm tra hình đồng màu chỉ phát hiện kích thước hoặc vùng đệm, không phát hiện đúng chiều xoay.
- **Bằng chứng.** [XCTest](../ios/ACITTests/PlaybackTests.swift) và [contract phép xoay](API_REFERENCE.md). Runtime chờ CI.

## 2026-12-01 — Truyền khung tới APK kiểm thử Android cài riêng

- **Phạm vi.** IPC truyền khung của hai APK debug thuộc ACIT.
- **Quyết định.** Tái sử dụng service đọc shared memory ở cả hai APK. Bảo vệ endpoint của camera-test bằng quyền chữ ký, xác minh UID gửi qua Messenger và kiểm tra UID, PID, pixel, timestamp ở lượt CI riêng.
- **Lý do.** Hai tiến trình trong cùng APK dùng chung UID. Lượt kiểm thử cài riêng xác minh thêm ranh giới package và UID.
- **Phương án khác.** Mở endpoint không có quyền sẽ làm mất kiểm soát nguồn gửi. Tạo service thứ hai trùng mã sẽ làm lệch contract kiểm tra.
- **Bằng chứng.** [Service dùng chung](../android/test-support/src/debug/java/org/acit/FrameConsumerService.kt), [manifest camera-test](../android/camera-test/src/debug/AndroidManifest.xml), [workflow](../.github/workflows/verification.yml). Runtime chờ CI.

## 2026-12-01 — Đánh giá MetalPetal cho đầu ra AVC iOS

- **Phạm vi.** Khâu dựng ảnh trước callback RGBA đồng bộ trên iOS.
- **Quyết định.** Giữ Core Image trong ứng dụng. Giữ MetalPetal 1.25.2 làm nguồn tham khảo về đích render CVPixelBuffer và cách chuyển không gian màu.
- **Lý do.** Đích GPU có thể giảm sao chép, nhưng chưa có số đo cho toàn đường đến dữ liệu RGBA mà CPU đọc được, gồm cả chờ render và chuyển màu.
- **Phương án khác.** Dùng MTIContext để dựng vào pixel buffer tái sử dụng rồi đo tại cùng consumer. Cần đo trên macOS và thiết bị trước khi chọn thư viện.
- **Bằng chứng.** [Đối chiếu mã nguồn và license](OPEN_SOURCE_RESEARCH.md), [bảng reuse](REUSE_MATRIX.md).

## 2026-12-01 — Xác thực UID của phản hồi truyền khung

- **Phạm vi.** Lượt instrumentation Android truyền RGBA qua Messenger.
- **Quyết định.** Chỉ đọc phản hồi khi `sendingUid` do hệ thống ghi trùng với UID của APK receiver. Log success ghi UID producer và consumer bên cạnh PID.
- **Lý do.** Dữ liệu UID trong Bundle do bên gửi cung cấp. UID của Messenger bổ sung kiểm tra danh tính trước khi producer dùng metadata và pixel trả về.
- **Phương án khác.** Chỉ kiểm tra UID nằm trong Bundle không xác minh được nguồn của tin nhắn phản hồi.
- **Bằng chứng.** [Instrumentation producer](../android/app/src/androidTest/java/org/acit/ProcessPlaybackFixture.kt), [workflow](../.github/workflows/verification.yml), [Messenger UID](https://developer.android.com/reference/android/os/Message#sendingUid).

## 2026-12-01 — Kiểm tra URI đã chọn qua vòng đời Activity

- **Phạm vi.** Kiểm thử Android cho cấu hình phát và URI ảnh khi Activity được tạo lại.
- **Quyết định.** Trả URI ảnh xanh từ MediaStore qua kết quả giả lập của `ACTION_OPEN_DOCUMENT`, dùng cùng fixture với bài kiểm tra headless. Đối chiếu pixel giữa ảnh và thời gian khung trước và sau `recreate()`.
- **Lý do.** Bài kiểm thử bao phủ luồng nhận kết quả, lưu và đọc URI, mở ảnh và trình bày khung. Fixture chạy độc lập với bố cục giao diện của trình chọn tệp. Cấp quyền URI từ trình chọn tệp hệ thống cần bài kiểm tra riêng.
- **Bằng chứng.** [Activity fixture](../android/app/src/androidTest/java/org/acit/ActivityFixture.kt), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Giữ thời gian nguồn tại đầu nhận khung camera

- **Phạm vi.** Core dùng chung và hai đầu nhận camera kiểm thử, BGRA của AVCaptureSession và YUV của Android NDK.
- **Quyết định.** Thêm `acit_deliver_planes_at` cho timestamp nanô giây do nguồn cung cấp. Core chọn chế độ thời gian khi nhận khung đầu tiên. Camera iOS quy đổi chênh lệch `CMTime` kể từ khung đầu bằng phép tính hữu tỉ. Android NDK dùng chênh lệch giữa timestamp `AImage` hiện tại và khung đầu.
- **Lý do.** Nhịp camera có thể dao động và khung có thể bị bỏ. Ánh xạ theo sequence/FPS làm mất các khoảng thời gian đó tại đầu nhận.
- **Phương án khác.** Đính thời gian nguồn ngoài frame view sẽ để đầu nhận native tiếp tục dùng thời gian tạo theo FPS.
- **Bằng chứng.** [Hợp đồng C](API_REFERENCE.md), [bài kiểm tra core](../tests/session_test.cpp), [XCTest BGRA](../ios/ACITTests/HardwareCameraTests.swift), [Android NDK YUV](../android/camera-test/src/main/cpp/ndk_camera.cpp), [CMTime](https://developer.apple.com/documentation/coremedia/cmtime-api).

## 2026-12-01 — Khôi phục giới hạn khi dịch vụ cài APK của máy ảo 16 KB dừng

- **Phạm vi.** Bước chuẩn bị máy ảo 16 KB trên GitHub Actions.
- **Quyết định.** Khi cài APK báo dịch vụ `package` mất kết nối hoặc vắng mặt, khởi động lại cùng máy ảo một lần và lưu log từng lần. Kiểm tra trang nhớ và instrumentation trên máy ảo đã cài đủ APK.
- **Lý do.** Job ghi nhận `system_server` dừng trước khi instrumentation bắt đầu. Giới hạn lần thử giữ cho lỗi APK và lỗi kiểm thử tiếp tục làm CI thất bại.
- **Bằng chứng.** [Log job](https://github.com/defu2005/ACIT/actions/runs/46539826636/job/142275284216), [logcat và hiện trạng bộ nhớ](https://github.com/defu2005/ACIT/actions/runs/46539826636/artifacts/15437142553), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Dùng chung đầu nhận YUV cho Camera2, CameraX và NDK

- **Phạm vi.** Probe YUV trong APK camera-test.
- **Quyết định.** Truyền ba vùng đọc được của `ByteBuffer` qua JNI khi ảnh còn mở. Dùng đầu nhận native của probe NDK để kiểm tra kích thước, pixel giữa ảnh, số thứ tự và thời gian từ cảm biến.
- **Lý do.** Core có thể kiểm tra trực tiếp plane có padding và chroma đan xen. Kết quả ghi được tại cùng đầu nhận cho cả ba API camera.
- **Phương án khác.** Chuẩn hóa ảnh qua bitmap hoặc mảng byte trước JNI sẽ thêm sao chép và thay đổi bố cục cần kiểm tra.
- **Bằng chứng.** [Consumer Kotlin](../android/camera-test/src/androidTest/java/org/acit/cameratest/NativeYuvConsumer.kt), [JNI](../android/camera-test/src/main/cpp/ndk_camera.cpp), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Đặt tên riêng cho ảnh thử MediaStore

- **Phạm vi.** Ảnh PNG xanh dùng trong probe đầu nhận và ca khôi phục URI của Activity.
- **Quyết định.** Tạo tên PNG có UUID cho mỗi lượt chèn và ghi tên trong thông báo lỗi. Mỗi ca dọn URI của mình.
- **Lý do.** API 29 ghi lỗi ràng buộc duy nhất trên `files._data` khi ca kế tiếp dùng lại cùng tên. Hai ca có thể chạy độc lập với các bản ghi MediaStore khác.
- **Phương án khác.** Dùng chung một URI cho hai ca sẽ gắn vòng đời của chúng với nhau.
- **Bằng chứng.** [Log Android](https://github.com/defu2005/ACIT/actions/runs/46543049664/job/142286457285), [logcat API 29](https://github.com/defu2005/ACIT/actions/runs/46543049664/artifacts/15438511808), [fixture](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt).

## 2026-12-01 — Kiểm tra NV21 của Camera1 tại đầu nhận native

- **Phạm vi.** Probe preview, chụp JPEG và khởi động lại preview trong APK camera-test.
- **Quyết định.** Sao chép mảng callback vào một direct buffer tái sử dụng, truyền hai plane Y và VU qua JNI và đọc pixel ở đầu nhận chung. Thời gian tính từ lúc nhận callback đầu tiên vì preview callback Camera1 cung cấp mảng byte.
- **Lý do.** Giữ cùng đường kiểm tra kích thước, pixel và thứ tự như các probe camera khác, đồng thời bao phủ bố cục VU và khoảng thời gian khi khởi động lại preview.
- **Phương án khác.** Giữ mảng Java trong JNI sẽ làm đường truyền Camera1 khác với quy ước direct buffer hiện có.
- **Bằng chứng.** [Probe Camera1](../android/camera-test/src/androidTest/java/org/acit/cameratest/LegacyCameraFixture.kt), [JNI](../android/camera-test/src/main/cpp/ndk_camera.cpp), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Chuẩn bị chạy soak iOS trên thiết bị trong 24 giờ

- **Phạm vi.** XCTest chạy liên tục trên iPhone hoặc iPad đã provision.
- **Quyết định.** Trong bài test vật lý, giữ màn hình thức và phục hồi thiết lập idle timer khi thoát. Lệnh chạy dành 24 giờ 5 phút cho phát liên tục, khởi động và ba lượt restart.
- **Lý do.** Mục tiêu là đo tải và độ ổn định trong cùng một phiên foreground. Giới hạn mặc định của XCTest khi bật timeout là 600 giây.
- **Phương án khác.** Đổi Auto-Lock toàn thiết bị sẽ ảnh hưởng cả các ứng dụng khác.
- **Bằng chứng.** [Bài soak iOS](../ios/ACITTests/PlaybackSoakTests.swift), [lệnh chạy](BENCHMARK.md#continuous-playback-and-restart), [XCTest executionTimeAllowance](https://developer.apple.com/documentation/xctest/xctestcase/executiontimeallowance).

## 2026-12-01 — Xác thực số đo restart trong báo cáo soak Android

- **Phạm vi.** Công cụ thu bằng chứng soak từ thiết bị Android.
- **Quyết định.** Chỉ ghi bản tổng kết khi báo cáo có đủ ba thời gian restart và có checkpoint với lượt chạy từ 60 giây.
- **Lý do.** Thời lượng và mã thoát không xác nhận các phần số đo này đã được ghi. Hai trường đã có sẵn trong báo cáo instrumentation.
- **Bằng chứng.** [Công cụ thu bằng chứng](../tools/run_android_soak.py), [kiểm thử bộ đọc](../tests/android_soak_evidence_test.py).

## 2026-12-01 — Đo tài nguyên theo cấu hình playback

- **Phạm vi.** Benchmark synthetic và AVC trên Android và iOS, gồm cấu hình giải mã YUV trên iOS Simulator.
- **Quyết định.** Dùng lại bộ đo tài nguyên từ soak. Ghi chênh lệch CPU process và số đo bộ nhớ trước khi phát và sau khi dọn phiên. Android ghi PSS, còn iOS ghi RSS cao nhất của process.
- **Lý do.** Mỗi cấu hình có thể đối chiếu FPS, thời gian xử lý và tài nguyên từ cùng lượt thử. Lấy mẫu ở hai đầu giúp tránh đưa phép đọc bộ nhớ vào callback từng khung.
- **Bằng chứng.** [Benchmark Android](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt), [benchmark iOS](../ios/ACITTests/PlaybackBenchmarkTests.swift), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Thu thập trạng thái MediaCodec khi hết thời gian chờ AVC

- **Phạm vi.** Giải mã video tuần tự Android và lỗi chờ khung đầu tiên trên AVD API 35 với trang 16 KB.
- **Quyết định.** Ghi tên decoder, vị trí đọc, số mẫu đã nạp, cờ cuối luồng, PTS cuối và mã dequeue khi hết thời gian chờ. Đặt lại bộ đếm sau khi tua lùi.
- **Lý do.** Log ghi nhận `c2.goldfish.h264.decoder` đã cấu hình xong nhưng chưa rõ decoder hết input hay còn chờ output. Một job trước đã qua cùng kiểm tra và cũng có cảnh báo FFmpeg của emulator, nên cảnh báo đó chưa giải thích được lỗi.
- **Phương án khác.** Tăng giới hạn chờ hoặc thử lại tự động có thể che mất sự cố trước khi tìm được điều kiện tái hiện. Giữ nguyên 5 giây và kiểm tra pixel nghiêm ngặt.
- **Kiểm chứng.** Kotlin biên dịch với API 35. Kết quả runtime của thay đổi đang chờ. [Job lỗi](https://github.com/defu2005/ACIT/actions/runs/46566344834/job/142366148188) · [Job qua cùng kiểm tra](https://github.com/defu2005/ACIT/actions/runs/46560825032/job/142347549455) · [Mã decoder](../android/app/src/main/java/org/acit/SequentialVideoFrames.kt)

## 2026-12-01 — Xác minh riêng hai đường camera trên Cuttlefish

- **Phạm vi.** Nghiệm thu AOSP Virtual Camera và camera đối chứng trên Cuttlefish.
- **Quyết định.** Dùng camera từ vendor HAL làm đối chứng, kiểm tra riêng đăng ký Binder và ID của framework Virtual Camera, rồi lấy ảnh từ từng ID.
- **Lý do.** Cấu hình camera vendor trong sản phẩm Cuttlefish và đăng ký framework Virtual Camera nằm ở hai nhánh nguồn khác nhau. Chụp thành công từ camera mặc định chỉ xác nhận đường vendor.
- **Phương án khác.** Chỉ dựa vào số camera nhìn thấy hoặc tên sản phẩm sẽ bỏ qua ánh xạ ID theo thiết bị ảo.
- **Kiểm chứng.** Đã đọc cấu hình Cuttlefish, giao diện AIDL và mã đăng ký, session, renderer tại các SHA đã ghi. Build và runtime lab đang chờ. [Kiểm tra lab](CAMERA_HAL_INJECTION.md) · [Nguồn và giấy phép](CODE_PROVENANCE.md)

## 2026-12-01 — Kiểm tra đổi hướng CameraX trong phiên đang chạy

- **Phạm vi.** ImageAnalysis từ camera trước và sau trong APK kiểm thử độc lập.
- **Quyết định.** Đổi hướng đích từ 0° sang 90° khi use case đang bind. So sánh metadata từng phía với CameraInfo và dùng cùng đầu nhận YUV native để kiểm tra pixel, số thứ tự và timestamp.
- **Lý do.** Ca kiểm tra cũ ghi một giá trị hướng. Hai mẫu trong cùng phiên kiểm tra được việc cập nhật metadata và duy trì đầu nhận khi đổi hướng.
- **Phương án khác.** Tạo lại use case sẽ kiểm tra khởi tạo theo hướng mới. Ca quay màn hình cần kiểm tra preview riêng.
- **Kiểm chứng.** Ca trước và sau đều qua trên AVD API 35 tại `c093b66`, với metadata hướng mới, sequence và timestamp tăng. [Artifact runtime](https://github.com/defu2005/ACIT/actions/runs/46570357642/artifacts/15451542395) · [API CameraX](https://developer.android.com/reference/androidx/camera/core/ImageAnalysis#setTargetRotation(int)).

## 2026-12-01 — Tăng RAM của AVD 16 KB sau khi low-memory killer dừng đầu nhận

- **Phạm vi.** AVD CI 16 KB. Mục này thay thế cấu hình 4 GB ghi ở trên.
- **Quyết định.** Cấp 6144 MB cho cả lần khởi động đầu và lần khôi phục khi cài APK. Lưu bộ nhớ host trước khi boot và bộ nhớ guest trước instrumentation và khi kết thúc.
- **Lý do.** Với 4096 MB, job `142366966112` ghi rõ Android low-memory killer đã dừng `org.acit:frame_consumer` khi cả các tiến trình hệ thống đang bị dừng. Runner Ubuntu x64 chuẩn của repository công khai có 16 GB RAM.
- **Phương án khác.** Chạy lại IPC sau khi mất kết nối sẽ không phân biệt được sự cố thiếu RAM. Giữ các cổng xác nhận kích thước trang, IPC và pixel.
- **Kiểm chứng.** [Logcat và kết quả instrumentation](https://github.com/defu2005/ACIT/actions/runs/46566588642/artifacts/15450211163) · [Cấu hình CI](../.github/workflows/verification.yml) · [Cấu hình runner GitHub](https://docs.github.com/en/actions/reference/runners/github-hosted-runners). Runtime với 6144 MB đang chờ.

## 2026-12-01 — Thỏa thuận layout trước khi cấp bộ nhớ cho đầu nhận debug Android

- **Phạm vi.** Đường truyền Binder và SharedMemory giữa các tiến trình debug, gồm APK kiểm thử camera độc lập.
- **Quyết định.** Yêu cầu và xác nhận định dạng cùng kích thước qua Messenger trước khi cấp bộ nhớ. Kiểm tra lại format, stride và kích thước ở mỗi frame. Dùng RGBA8888 với 320×180 trong APK phát và 640×360 khi gửi sang APK độc lập.
- **Lý do.** Đầu nhận có thể báo cấu hình không hỗ trợ trước khi producer khởi động decoder hoặc cấp bộ đệm. Hai kích thước kiểm tra producer dùng đúng layout đã thống nhất.
- **Phương án khác.** Công bố danh sách nhiều định dạng chỉ có ích khi đầu nhận có thể đọc từng định dạng. Đầu nhận debug hiện hỗ trợ RGBA8888.
- **Kiểm chứng.** Instrumentation buộc đầu nhận từ chối BGRA8888 và 1281×360, sau đó xác nhận ba frame tại từng layout hợp lệ. [Luồng IPC](CAMERA_INJECTION.md) · [Probe](../android/app/src/androidTest/java/org/acit/ProcessPlaybackFixture.kt). Kết quả runtime đang chờ.

## 2026-12-01 — Kiểm tra hướng JPEG từ Camera2 trong APK độc lập

- **Phạm vi.** Ảnh chụp từ Camera2 ở phiên kiểm thử trước và sau trên AVD.
- **Quyết định.** Yêu cầu hướng JPEG 90° ở kích thước không vuông. Xác minh EXIF xoay 90° với kích thước gốc hoặc raster đổi chiều rộng và chiều cao cùng EXIF trung tính. Giữ kiểm tra YUV và pixel JPEG.
- **Lý do.** Camera2 cho phép ghi hướng trong EXIF hoặc xoay dữ liệu ảnh. Kích thước ImageReader vẫn là kích thước gốc khi HAL xoay raster.
- **Phương án khác.** Chỉ xem `CaptureRequest` sẽ bỏ qua kết quả ảnh. Chỉ nhận EXIF sẽ loại bỏ cách xoay raster mà Camera2 hỗ trợ.
- **Kiểm chứng.** [Probe Camera2](../android/test-support/src/main/java/org/acit/CameraFixture.kt) · [Cổng CI](../.github/workflows/verification.yml) · [Hợp đồng JPEG Camera2](https://developer.android.com/reference/android/hardware/camera2/CaptureRequest#JPEG_ORIENTATION). Runtime đang chờ. Màu đồng nhất của fixture hiện tại chỉ chứng minh việc đổi trục ở nhánh raster.

## 2026-12-01 — Bảo toàn phiên playback Android khi nhận lệnh lặp

- **Phạm vi.** Vòng đời của một đối tượng Playback do worker Android quản lý.
- **Quyết định.** Giữ phiên native đang hoạt động khi nhận Start trùng. Bỏ qua Pause hoặc Resume nếu trạng thái đã đúng.
- **Lý do.** Start trùng có thể thay handle và lịch gửi frame. Lệnh Pause hoặc Resume trùng có thể bị native từ chối và kết thúc phiên đang dùng.
- **Phương án khác.** Tạo phiên mới sẽ đặt lại sequence. Đổi quy tắc trạng thái trong C ABI sẽ ảnh hưởng các caller native khác.
- **Kiểm chứng.** Instrumentation tại `4204b5a` đã qua trên API 29, API 35 chuẩn và API 35 16 KB. Ca kiểm tra đầu nhận im lặng khi pause và tiếp tục với đúng sequence và timestamp. [Playback](../android/app/src/main/java/org/acit/Playback.kt) · [Kết quả](TEST_REPORT.md#hosted-verification).

## 2026-12-01 — Giữ thứ tự lệnh Pause và Resume trong phiên iOS

- **Phạm vi.** Lệnh điều khiển từ SwiftUI đến actor PlaybackControl.
- **Quyết định.** Đánh số lệnh trong giao diện theo từng phiên. Actor chỉ áp dụng lệnh mới hơn số đã xử lý.
- **Lý do.** Hai Task gửi lệnh có thể vào actor khác thứ tự người dùng bấm. Lệnh cũ đến muộn có thể khiến trạng thái thực khác nhãn nút.
- **Phương án khác.** Hủy Task cũ vẫn cần xác định lệnh nào được áp dụng nếu Task đã đến actor. Số thứ tự cũng kiểm tra được khi cố tình gửi đảo thứ tự.
- **Kiểm chứng.** XCTest trên Simulator tại `7afa894` đã qua khi gửi lệnh cũ sau cả Pause và Resume, xác nhận trạng thái, số thứ tự và timestamp vẫn đúng. [Điều khiển phiên](../ios/ACIT/Playback.swift) · [Giao diện](../ios/ACIT/ACITApp.swift) · [Kết quả](TEST_REPORT.md#hosted-verification).

## 2026-12-01 — Giải phóng tài nguyên Camera2 khi callback đến sát hạn chờ

- **Phạm vi.** Mở thiết bị và cấu hình session trong ca Camera2 chụp ảnh và quay video.
- **Quyết định.** Khi chờ thất bại, hủy future để callback đến sau tự đóng tài nguyên. Nếu callback đã hoàn tất ngay sau khi hết hạn, luồng đang chờ nhận và đóng tài nguyên trước khi báo lỗi.
- **Lý do.** Callback có thể hoàn tất giữa lúc thao tác chờ ném lỗi và lúc future bị hủy. Khi đó tài nguyên chưa vào khối `use` và callback đã chuyển quyền sở hữu.
- **Phương án khác.** Tăng timeout sẽ dời thời điểm xảy ra race. Đóng trên cả hai luồng làm quyền sở hữu khó xác định.
- **Kiểm chứng.** Kotlin instrumentation đã biên dịch. Kiểm thử JVM cục bộ kiểm tra đường thành công, callback trước và sau khi hủy, lỗi đóng tài nguyên và lỗi future. [Ca ảnh](../android/test-support/src/main/java/org/acit/CameraFixture.kt) · [Ca video](../android/camera-test/src/androidTest/java/org/acit/cameratest/Camera2Recording.kt). Kết quả Camera2 trên AVD đang chờ.

## 2026-12-01 — Đưa hai plane NV12 của Core Video tới đầu nhận native iOS

- **Phạm vi.** Ca camera trước và sau với NV12 video-range và ca Core Video tổng hợp trên Simulator.
- **Quyết định.** Đọc trực tiếp plane Y và UV xen kẽ của CVPixelBuffer trong thời gian khóa. Truyền địa chỉ, chiều dài và stride riêng tới C ABI, giữ timestamp gốc tương đối và kiểm tra byte tại tâm trong callback.
- **Lý do.** Đường BGRA hiện có chỉ kiểm tra buffer đóng gói. Mẫu NV12 có pixel tâm khác nền, nên phát hiện sai plane, thứ tự U/V và vị trí đọc.
- **Phương án khác.** Chuyển NV12 sang BGRA sẽ bỏ mất khả năng kiểm tra layout plane gốc.
- **Kiểm chứng.** [XCTest](../ios/ACITTests/HardwareCameraTests.swift) · [Định dạng Core Video](https://developer.apple.com/documentation/corevideo/kcvpixelformattype_420ypcbcr8biplanarvideorange). Xcode CI và runtime thiết bị thật đang chờ.

## 2026-12-01 — Kiểm tra điều kiện chạy Cuttlefish trên Linux CI

- **Phạm vi.** Runner Ubuntu x64 và khả năng dùng image Cuttlefish đã build sẵn.
- **Quyết định.** Thu bằng chứng trong job Linux release bằng lệnh đọc cấu hình, thử mở thiết bị kernel và đọc phiên bản API KVM. Lưu log chung với artifact của commit.
- **Lý do.** Có cờ ảo hóa CPU hoặc một thiết bị KVM chưa đủ để biết tài khoản runner có mở được thiết bị và các đường phụ trợ. Dữ liệu này giúp chọn host cho lần thử boot.
- **Phương án khác.** Tải image và cài host package ngay từ đầu sẽ tốn dung lượng trước khi biết quyền truy cập thiết bị kernel.
- **Kiểm chứng.** Trên WSL và runner, probe ghi nhận module vhost-vsock có mặt, TUN mở được và tài khoản mặc định bị từ chối truy cập KVM và vhost-vsock. Runner có 15 GiB RAM và 88 GiB đĩa khả dụng. [Runner artifact](https://github.com/defu2005/ACIT/actions/runs/46573071883/artifacts/15451840718) · [Điều kiện Cuttlefish](https://source.android.com/docs/devices/cuttlefish/get-started).
- **Bổ sung.** Cùng UID runner và nhóm `kvm`, probe đã mở được cả KVM và vhost-vsock. [Artifact](https://github.com/defu2005/ACIT/actions/runs/46573499975/artifacts/15451926163).

## 2026-12-01 — Thử boot Cuttlefish với cặp artifact AOSP 16968706

- **Phạm vi.** Runner Linux GitHub Actions và image AOSP userdebug x86_64.
- **Quyết định.** Dùng host package và guest image cùng build ID. Lưu manifest, SHA-256, log khởi động và trạng thái Binder của provider.
- **Lý do.** Danh sách cài đặt xác nhận executable và init file của Virtual Camera có trong build. Runner đã chứng minh có quyền mở thiết bị kernel cần thiết với nhóm `kvm`.
- **Phương án khác.** Build AOSP đầy đủ cần máy có đủ bộ nhớ và dung lượng cho source checkout.
- **Kiểm chứng.** Đã xác nhận cả hai artifact tải được qua HTTP range. Boot và đăng ký Binder đang chờ. [Workflow](../.github/workflows/cuttlefish-lab.yml) · [Build AOSP](https://ci.android.com/builds/submitted/16968706/aosp_cf_x86_64_only_phone-userdebug/latest/view/BUILD_INFO).

## 2026-12-01 — Bỏ máy ảo OpenWrt khỏi ca boot camera Cuttlefish

- **Phạm vi.** Lệnh boot userdebug trên runner GitHub.
- **Quyết định.** Đặt `--enable_wifi=false` và tắt gửi thống kê ẩn danh. Kiểm tra SHA-256 của hai archive trước khi giải nén.
- **Lý do.** Lần boot đầu ghi nhận OpenWrt crosvm thoát khi tạo PCI root hub. Cấu hình upstream chỉ khởi động máy ảo phụ này khi bật đường Wi-Fi mô phỏng. Ca camera dùng ADB qua kết nối cục bộ.
- **Phương án khác.** Tăng timeout sẽ kéo dài thời gian đợi sau khi tiến trình phụ đã thoát.
- **Kiểm chứng.** [Log và SHA-256 lần đầu](https://github.com/defu2005/ACIT/actions/runs/46574534768/artifacts/15452043895) · [Workflow](../.github/workflows/cuttlefish-lab.yml). Boot với cấu hình mới đang chờ.

## 2026-12-01 — Khôi phục AVD 16 KB khi system_server crash giữa instrumentation

- **Phạm vi.** Ca playback trên guest Android API 35 16 KB của CI.
- **Quyết định.** Dùng chung một lần khởi động lại cho lỗi dịch vụ cài đặt hoặc thông báo instrumentation xác nhận hệ thống đã crash. Lưu log lần đầu và chạy lại đủ cổng page size, pixel và IPC.
- **Lý do.** Với 6144 MB, guest báo 6072632 kB RAM và cài APK thành công. Logcat ghi `system_server` nhận SIGSEGV trước khi instrumentation báo hệ thống đã crash.
- **Phương án khác.** Retry cho mọi lỗi instrumentation có thể che lỗi pixel, codec hoặc IPC. Chỉ retry theo dấu hiệu lỗi hạ tầng đã quan sát.
- **Kiểm chứng.** [Logcat và cấu hình bộ nhớ](https://github.com/defu2005/ACIT/actions/runs/46570541839/artifacts/15452169477) · [Workflow](../.github/workflows/verification.yml). Kết quả CI với nhánh khôi phục mới đang chờ.

## 2026-12-01 — Thử boot cùng image Cuttlefish bằng QEMU/KVM

- **Phạm vi.** Workflow camera lab với build AOSP 16968706.
- **Quyết định.** Dùng backend `qemu_cli` có sẵn trong Cuttlefish và QEMU x86 từ Ubuntu. Bật console để thu chẩn đoán guest sớm.
- **Lý do.** Tắt Wi-Fi mô phỏng đã bỏ lỗi OpenWrt khỏi log. crosvm chính vẫn dừng tiến triển ở bước dựng thiết bị ảo, còn kernel log và logcat trống khi hết hạn. QEMU dùng đường khởi tạo thiết bị khác trên cùng KVM và cùng guest image.
- **Phương án khác.** Giữ crosvm và tăng timeout không có căn cứ khi gần bảy phút không có thêm log.
- **Kiểm chứng.** QEMU 8.2.2 đã boot Android 17 userdebug và ADB ghi `sys.boot_completed=1`. [Artifact](https://github.com/defu2005/ACIT/actions/runs/46577012689/artifacts/15453531385) · [QEMU backend upstream](https://android.googlesource.com/device/google/cuttlefish/+/283645aacf6cdb56cc31a9362f54d412dbc132a1/host/libs/vm_manager/qemu_manager.cpp).
- **Bổ sung.** Shell không thể đọc executable của provider. Giữ lỗi đó làm bằng chứng chẩn đoán và tiếp tục kiểm tra init, CameraService và Binder với quyền shell hiện có. Danh sách tệp build đã xác nhận cả executable và init definition. Đăng ký runtime đang chờ.

## 2026-12-01 — Yêu cầu khởi động dịch vụ Virtual Camera theo cơ chế lazy Binder

- **Phạm vi.** Image Cuttlefish userdebug 16968706 đang chạy SELinux enforcing.
- **Quyết định.** Dùng `cmd -w virtual_camera help` với timeout 30 giây rồi kiểm tra lại trạng thái init và Binder.
- **Lý do.** `cmd virtual_camera help` và `service check` chỉ kiểm tra dịch vụ đã đăng ký. Upstream khai báo dịch vụ lazy và `cmd -w` gọi `waitForService` để yêu cầu khởi động.
- **Kiểm chứng.** Sau `cmd -w`, init báo `running`, Binder tìm thấy `virtual/0` và CameraService liệt kê provider với 0 thiết bị. SELinux vẫn enforcing. [Artifact](https://github.com/defu2005/ACIT/actions/runs/46591755183/artifacts/15460371674).
- **Bổ sung.** Ca lab dùng lệnh fixture chính thức của provider với ID riêng 9007. Yêu cầu CameraService thấy ID thực do provider trả về, xác nhận ID biến mất sau khi gỡ và kiểm tra camera nội bộ số 0 vẫn hiện diện. Capture độc lập vẫn là bước nghiệm thu riêng. [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Đưa APK Camera2 độc lập vào ca kiểm thử Cuttlefish

- **Phạm vi.** Fixture tổng hợp do provider AOSP tạo trên image userdebug.
- **Quyết định.** Build hai APK từ commit đang chạy, xác minh frame YUV qua JNI và pixel JPEG đã giải mã từ camera thử nghiệm. Lấy mẫu lưới 3×3 ở cả hai đầu ra để phát hiện ảnh phẳng. Gỡ camera thử nghiệm rồi chụp lại camera đối chứng.
- **Lý do.** Fixture upstream sinh hình Julia. Ba giá trị khác nhau trên lưới giúp phát hiện đường render trả khung trống. Ca màu đỏ hiện có vẫn áp dụng cho producer dùng fixture đỏ.
- **Kiểm chứng.** [Workflow](../.github/workflows/cuttlefish-lab.yml) · [Probe](../android/test-support/src/main/java/org/acit/CameraFixture.kt) · [Shader upstream](https://android.googlesource.com/platform/frameworks/av/+/475269ec44acec82792be6b01fb8e16357d4d2c8/services/camera/virtualcamera/util/EglProgram.cc). Kết quả YUV và JPEG trên Cuttlefish đang chờ.
- **Bổ sung.** Lần thử vòng đời đầu tiên boot và tìm thấy provider qua Binder, nhưng lệnh tạo fixture trả mã 95. Workflow lưu cả stderr của lệnh, logcat trực tiếp từ guest và thông tin SurfaceFlinger khi tạo fixture thất bại. Mã nguồn AOSP kiểm tra extension EGL và khả năng cấp hardware buffer trước khi đăng ký camera. Lần đầu chưa đủ log để kết luận kiểm tra nào thất bại. [Artifact](https://github.com/defu2005/ACIT/actions/runs/46592528444/artifacts/15460875373) · [Mã provider](https://android.googlesource.com/platform/frameworks/av/+/475269ec44acec82792be6b01fb8e16357d4d2c8/services/camera/virtualcamera/VirtualCameraService.cc).

## 2026-12-01 — Đối chiếu GPU Virgl với SwiftShader trên Cuttlefish

- **Phạm vi.** Khởi tạo fixture Virtual Camera trên cùng image và backend QEMU/KVM.
- **Quyết định.** Thử `drm_virgl` theo tài liệu Cuttlefish và lưu thiết bị DRM có sẵn trên runner. Giữ `guest_swiftshader` làm tùy chọn chạy thủ công.
- **Lý do.** SurfaceFlinger trên ANGLE/SwiftShader không liệt kê `GL_EXT_YUV_target`, một trong ba extension mà provider kiểm tra. Log trả mã 95 chưa chứng minh được nhánh nào của provider thất bại.
- **Kiểm chứng.** QEMU Virgl dừng ở `egl: no drm render node available`. Runner có `card1` và thiếu render node. [Log Virgl](https://github.com/defu2005/ACIT/actions/runs/46594409467/artifacts/15460918059) · [Log SwiftShader](https://github.com/defu2005/ACIT/actions/runs/46593423701/artifacts/15461120649).
- **Bổ sung.** Trả mặc định về SwiftShader và kiểm tra render node trước khi chạy Virgl. Thu capture camera vendor trước khi tạo fixture để có bằng chứng đường camera Cuttlefish ngay cả khi tạo Virtual Camera thất bại. Điều kiện nghiệm thu fixture vẫn yêu cầu đúng ID và nội dung YUV/JPEG. [Workflow](../.github/workflows/cuttlefish-lab.yml).

## 2026-12-01 — Chỉ đóng gói target JNI cần thiết trong APK playback

- **Phạm vi.** APK debug và release playback cho arm64-v8a và x86_64.
- **Quyết định.** Chỉ định target `acit_android` trong external native build. CI từ chối APK chứa `libyuv.so` riêng và tiếp tục kiểm tra đủ ABI cùng notice libyuv.
- **Lý do.** APK release tại `a05ecb4` mang cả hai thư viện cho mỗi ABI. Bảng ELF `DT_NEEDED` của JNI x86_64 xác nhận không phụ thuộc `libyuv.so`. CMake đã liên kết target libyuv tĩnh.
- **Phương án khác.** Lọc thư viện khỏi ZIP ở bước đóng gói sẽ giữ một target build thừa. Chọn target thay đổi phạm vi build ngay tại Gradle.
- **Kiểm chứng.** [APK trước thay đổi](https://github.com/defu2005/ACIT/actions/runs/46566844668/artifacts/15449623539) · [Gradle](../android/app/build.gradle.kts) · [Cổng CI](../.github/workflows/verification.yml). Kết quả APK mới đang chờ.

## 2026-12-01 — Dùng chung phép xác thực báo cáo soak Android

- **Phạm vi.** Log Android instrumentation từ GitHub Actions và thiết bị thật.
- **Quyết định.** Thêm chế độ kiểm tra log đã lưu vào công cụ chạy soak. CI dùng chế độ này và lưu bản tổng kết khi khớp thời lượng, restart, checkpoint và mã hoàn thành.
- **Lý do.** Cả hai môi trường dùng cùng định dạng instrumentation và cần thống nhất tiêu chí nghiệm thu.
- **Bằng chứng.** [Công cụ soak](../tools/run_android_soak.py), [workflow](../.github/workflows/verification.yml), [kiểm thử parser](../tests/android_soak_evidence_test.py).

## 2026-12-01 — Bỏ lớp nền khi khung H.264 phủ đủ đầu ra iOS

- **Phạm vi.** Dựng khung AVC vào buffer RGBA của consumer iOS.
- **Quyết định.** Với track H.264 và phép biến đổi identity, dựng trực tiếp bằng Core Image khi extent trùng đích. Giữ đường composite cho ảnh cần đổi kích thước, xoay, lật hoặc có thể có alpha. So sánh hai đường 1080p/30 trong cùng job và đếm lần dựng qua nhánh bỏ composite để xác nhận cả hai nhánh thực sự được đo.
- **Lý do.** Khung đục phủ hết đích không cần nền đen. Vẫn dùng màu đích sRGB và bộ chuyển màu Core Image.
- **Phương án khác.** Đọc BGRA từ decoder và đổi thứ tự kênh bằng CPU sẽ cần kiểm chứng thêm cách xử lý metadata màu và biên buffer.
- **Bằng chứng.** [Probe so pixel](../ios/ACITTests/PlaybackTests.swift), [benchmark](../ios/ACITTests/PlaybackBenchmarkTests.swift), [metadata track của AVFoundation](https://developer.apple.com/documentation/avfoundation/avassettrack).
- **Kiểm chứng.** Giữ nhánh bỏ composite cho đích đúng kích thước. Tại `64c6525`, ca so pixel đã qua và benchmark BGRA đạt 1,17 FPS so với 0,87 FPS của nhánh có composite trên cùng Simulator. Giữ BGRA mặc định trong khi còn thiếu đối chiếu decoder trên thiết bị thật. [Số liệu](BENCHMARK.md#ios-avc-playback).

## 2026-12-01 — Kiểm tra metadata xoay AVC tại đầu nhận iOS

- **Phạm vi.** XCTest cho track AVC có display matrix xoay 90°.
- **Quyết định.** Dùng lại MP4 đã có trong probe Android. Kiểm tra pixel giữa và góc ảnh sau khi aspect fit vào đích dọc 48×64 và đích ngang 64×48. Xác nhận cả hai đi qua nhánh hỗ trợ biến đổi track.
- **Lý do.** Tệp có khung mã hóa ngang và kích thước hiển thị dọc. Vị trí vùng đệm đen cho biết phép biến đổi của track đã được áp dụng trước khi dựng khung RGBA.
- **Bằng chứng.** [Ca XCTest](../ios/ACITTests/PlaybackTests.swift), [cấu hình bundle](../ios/project.yml), [nguồn gốc fixture](CODE_PROVENANCE.md).

## 2026-12-01 — Giữ các job Android trong hàng đợi CI

- **Phạm vi.** Nhóm concurrency của job Android trên mỗi Git ref.
- **Quyết định.** Dùng `queue: max` của GitHub Actions. Giữ nguyên nhóm theo ref để mỗi lần chỉ chạy một job Android trong nhóm.
- **Lý do.** Hàng đợi mặc định có một vị trí chờ, nên một lượt push mới có thể thay job đang đợi và làm mất bằng chứng gắn với SHA đó.
- **Phương án khác.** Đợi job bắt đầu rồi mới push duy trì bằng chứng nhưng trì hoãn các commit sẵn sàng.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [cú pháp GitHub](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency#example-queueing-multiple-pending-runs).
- **Kiểm chứng.** API Concurrency Groups ghi nhận hai job cùng chờ sau lượt push `371e87b`. Khi job thuộc cấu hình cũ bắt đầu, GitHub hủy job mới với thông báo một job chờ cùng nhóm có ưu tiên cao hơn. Cần kiểm chứng hàng đợi sau khi nhóm chỉ còn các lượt dùng `queue: max`. [Lượt CI chuyển tiếp](https://github.com/defu2005/ACIT/actions/runs/46558790527).

## 2026-12-01 — Ghi checksum APK đã cài trong hồ sơ soak Android

- **Phạm vi.** Hồ sơ môi trường của bài soak trên thiết bị và AVD.
- **Quyết định.** Hỏi Package Manager đường dẫn của gói playback và instrumentation, rồi tính SHA-256 từng APK bằng shell trên thiết bị. Ghi rõ khi môi trường không đọc được APK. CI chạy cùng công cụ và lưu đầy đủ hồ sơ.
- **Lý do.** SHA của checkout trên host có thể khác bản dựng APK đang cài. Checksum cho phép đối chiếu gói đã thực thi với artifact của CI.
- **Bằng chứng.** [Công cụ soak](../tools/run_android_soak.py), [workflow](../.github/workflows/verification.yml), [Package Manager](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/pm/PackageManagerShellCommand.java).

## 2026-12-01 — Giữ tên decoder trong dòng benchmark AVC Android

- **Phạm vi.** Kiểm tra log benchmark Android trên GitHub Actions.
- **Quyết định.** Sau các trường tài nguyên bắt buộc, cho phép hậu tố `decoder=` hiện có.
- **Lý do.** Job đã ghi đủ sáu dòng số đo nhưng regex kết thúc ngay sau PSS, khiến ba dòng AVC bị loại trước khi CI chuyển sang các AVD kế tiếp.
- **Bằng chứng.** [Log Android](https://github.com/defu2005/ACIT/actions/runs/46557046950/job/142334645908), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Đối chiếu APK đã cài trên AVD với bản dựng CI

- **Phạm vi.** Bài soak chạy với hai APK nguyên khối do cùng job Android cài trên AVD.
- **Quyết định.** Tính checksum của APK instrumentation trong bước đóng gói và đối chiếu SHA-256 của hai gói đã cài với tệp do job dựng. Lưu kết quả đối chiếu trong artifact soak.
- **Lý do.** Bản ghi thiết bị và bản ghi build cùng cần dẫn đến đúng hai tệp APK đã thực thi.
- **Bằng chứng.** [Workflow](../.github/workflows/verification.yml), [hồ sơ soak](BENCHMARK.md#continuous-playback-and-restart).

## 2026-12-01 — Kiểm tra khởi động lại phiên capture iOS

- **Phạm vi.** XCTest AVCaptureSession cho camera trước và sau trên thiết bị thật.
- **Quyết định.** Chạy, dừng và chạy lại cùng cấu hình AVCaptureSession trên hàng đợi capture. Mỗi lượt dùng một đầu nhận native mới để kiểm tra vùng nhớ BGRA và timestamp tính từ khung đầu của lượt đó.
- **Lý do.** Ba khung trong lượt đầu chỉ xác nhận khởi động ban đầu. Bài kiểm tra cần xác nhận session và output có thể sử dụng lại sau khi dừng.
- **Bằng chứng.** [XCTest thiết bị](../ios/ACITTests/HardwareCameraTests.swift), [điều kiện chạy](IOS.md).

## 2026-12-01 — Áp dụng góc xoay của track trong đường giải mã tuần tự Android

- **Phạm vi.** Playback Android dùng MediaCodec và libyuv.
- **Quyết định.** Giữ góc xoay bội 90° từ MediaExtractor. Áp dụng cùng góc người dùng chọn trong phép đổi tọa độ Canvas hiện có. Theo dõi góc trong cache ma trận để đổi đúng khi nguồn chuyển sang bộ giải mã tương thích.
- **Lý do.** Bộ giải mã trả plane không xoay khi không có output surface. Xoay trong bước dựng hiện có giữ đường đọc PTS tuần tự cho tệp có metadata xoay.
- **Phương án khác.** Xoay riêng bitmap đã giải mã sẽ cần thêm buffer trung gian trước bước fit, fill hoặc mirror.
- **Bằng chứng.** [ADR](ADR/0003-android-sequential-video.md), [probe RGBA](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [MediaFormat](https://developer.android.com/reference/android/media/MediaFormat#KEY_ROTATION).

## 2026-12-01 — Xác minh chiều xoay bằng fixture hai màu

- **Phạm vi.** Probe xoay track AVC trên Android và iOS.
- **Quyết định.** Dùng cùng clip với nửa trái xanh, nửa phải đỏ và display matrix xoay ngược chiều kim đồng hồ 90°. Đối chiếu màu trên và dưới sau khi giải mã. Android còn đối chiếu góc quay đối chiều do người dùng chọn.
- **Lý do.** Clip đỏ đồng nhất cho biết kích thước và vùng đệm sau xoay 90°, nhưng cho cùng pixel nếu xoay ngược chiều.
- **Bằng chứng.** [Lệnh tạo và checksum](CODE_PROVENANCE.md), [probe Android](../android/app/src/androidTest/java/org/acit/PlaybackFixture.kt), [XCTest](../ios/ACITTests/PlaybackTests.swift).

## 2026-12-01 — Đối chiếu lại hiệu năng nhánh AVC trên iOS

- **Phạm vi.** So sánh hai đường dựng BGRA và đường giải mã YUV ở 1080p/30.
- **Quyết định.** Cập nhật nhận định hiệu năng của mục “Bỏ lớp nền khi khung H.264 phủ đủ đầu ra iOS”. Giữ nhánh đã qua kiểm tra pixel. Mở cờ XCTest để đo cả ba đường trên thiết bị thật. Chưa có kết luận đường BGRA nào nhanh hơn ổn định.
- **Lý do.** Lượt `7fca00c` ghi 1,00 FPS khi bỏ composite và 1,24 FPS khi giữ composite, đảo thứ tự của lượt `64c6525`.
- **Bằng chứng.** [Số liệu và lệnh thử](BENCHMARK.md#ios-avc-playback), [log lặp](https://github.com/defu2005/ACIT/actions/runs/46559285344/job/142342274828).

## 2026-12-01 — Chuyển hệ tọa độ của phép xoay track iOS

- **Phạm vi.** Phép biến đổi track MP4 trước khi Core Image dựng khung RGBA.
- **Quyết định.** Đổi dấu hệ số chéo và thành phần tịnh tiến theo trục Y khi chuyển từ tọa độ video sang tọa độ Core Image. Bước bố trí tiếp theo tiếp tục đưa extent đã xoay về gốc.
- **Lý do.** Hai job Simulator độc lập cho thấy xanh phía trên và đỏ phía dưới. FFmpeg đọc cùng display matrix cho đỏ phía trên và xanh phía dưới.
- **Bằng chứng.** [Mã nguồn](../ios/ACIT/FrameSource.swift), [log lỗi ban đầu](https://github.com/defu2005/ACIT/actions/runs/46560825032/job/142347549321), [fixture và lệnh tạo](CODE_PROVENANCE.md).
- **Kiểm chứng.** Clip hai màu cho đỏ phía trên và xanh phía dưới ở đầu nhận iOS sau bản sửa. XCTest Simulator và bản dựng arm64 chưa ký đều qua ở `e4b4233`. [Log xác minh](https://github.com/defu2005/ACIT/actions/runs/46566344834/job/142366148029).
- **Phép kiểm tra bổ sung.** XCTest dựng clip sang đích ngang với một góc xoay người dùng 90° theo chiều kim đồng hồ. Ca này yêu cầu màu trở về vị trí mã hóa ban đầu, xanh bên trái và đỏ bên phải. [XCTest](../ios/ACITTests/PlaybackTests.swift).

## 2026-12-01 — Xác minh dữ liệu đầu nhận Camera2 trong log lab

- **Phạm vi.** Trình kiểm tra Camera2 của AOSP/Cuttlefish và AVD.
- **Quyết định.** Yêu cầu một dòng kết quả và một mã thành công. Kiểm tra kích thước, số thứ tự và timestamp native, miền giá trị YUV/RGB và ngưỡng đỏ của fixture.
- **Lý do.** Mã thành công và tên các trường chưa đủ chứng minh JPEG và khung tại đầu nhận có đúng pixel.
- **Bằng chứng.** [Trình kiểm tra](../tools/check_camera_lab.py), [kiểm thử host](../tests/camera_lab_test.py), [log AVD](https://github.com/defu2005/ACIT/actions/runs/46560506197/job/142346457990).

## 2026-12-01 — Kiểm tra đầu nhận native qua các bước phục hồi Camera2

- **Phạm vi.** Instrumentation chuyển camera, ngắt kết nối và phục hồi khi một phía không khả dụng.
- **Quyết định.** Mỗi lượt mở camera dùng một đầu nhận YUV native riêng. CI đếm các lượt xác nhận số thứ tự và timestamp trong log của từng kịch bản.
- **Lý do.** Đầu nhận mới kiểm tra được khung sau khi chuyển camera hoặc mở lại, kể cả khi độ phân giải hoặc mốc thời gian đổi theo phiên capture.
- **Bằng chứng.** [Instrumentation Camera2](../android/camera-test/src/androidTest/java/org/acit/cameratest/CameraInstrumentation.kt), [workflow](../.github/workflows/verification.yml).

## 2026-12-01 — Giữ CPU thức trong bài soak Android

- **Phạm vi.** Instrumentation chạy dài trên APK playback debug.
- **Quyết định.** Dùng partial wake lock trong lúc chạy probe, tự hết hạn sau thời lượng yêu cầu cộng ba phút và giải phóng khi test kết thúc hoặc lỗi. CI kiểm tra quyền `WAKE_LOCK` trong debug và kiểm tra APK release không có quyền này.
- **Lý do.** Bài đo headless cần tiếp tục xử lý khi màn hình tắt. CPU ngủ sẽ cộng khoảng trống không thuộc pipeline vào phép đo.
- **Phương án khác.** Buộc màn hình luôn sáng sẽ thay đổi tải pin và nhiệt của bài đo.
- **Bằng chứng.** [Instrumentation](../android/app/src/androidTest/java/org/acit/PlaybackSoak.kt), [workflow](../.github/workflows/verification.yml), [Android PowerManager](https://developer.android.com/reference/android/os/PowerManager#PARTIAL_WAKE_LOCK).

## 2026-12-01 — Đo khoảng hụt nhịp callback trong benchmark

- **Phạm vi.** Các cấu hình thử phát Android và iOS có đầu nhận trực tiếp.
- **Quyết định.** Ghi khoảng cách callback lớn nhất và số chu kỳ mục tiêu vượt quá số khoảng cách callback đã quan sát, tính từ callback đầu đến callback cuối.
- **Lý do.** Khi khâu xử lý chậm, callback vẫn có thể đến theo số thứ tự liên tục. Số đo theo thời gian cho biết tốc độ thực hụt bao nhiêu nhịp so với mục tiêu FPS.
- **Phương án khác.** Cộng số lần đến trễ riêng lẻ sẽ bỏ qua phần thời gian hụt tích lũy giữa các callback.
- **Bằng chứng.** [Benchmark Android](../android/app/src/androidTest/java/org/acit/PlaybackBenchmark.kt), [benchmark iOS](../ios/ACITTests/PlaybackBenchmarkTests.swift), [workflow](../.github/workflows/verification.yml).
