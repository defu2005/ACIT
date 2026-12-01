# Phát triển ACIT song song với Codex Cloud

Kế hoạch này dành cho người điều phối và các phiên Codex Cloud cùng làm trên `defu2005/ACIT`. Nhánh tích hợp dự kiến là `codex/acit-cross-platform`. Mốc lập kế hoạch ngày 2026-12-01 là `08be8838171e4b693230e6bebab90aa2ad4d3173`. Khi mở một đợt mới, người điều phối xác nhận SHA mới nhất và gửi cùng một SHA cho mọi phiên trong đợt. Dùng [TASKS.md](../TASKS.md) làm nguồn trạng thái nghiệm thu và [roadmap](ROADMAP.md) để xem tiến độ theo giai đoạn.

## Kế hoạch theo đợt

| Đợt | Phiên chạy | Đầu ra để chuyển đợt |
| --- | --- | --- |
| 0. Chuẩn bị | Điều phối | Xác nhận repo, nhánh, SHA, quyền tạo nhánh và khả năng runner. Ghi phiên bản công cụ, kết quả CI gần nhất và ai đang giữ thiết bị. Chỉ định owner cho từng nhóm tệp. |
| 1. Xử lý độc lập | `CORE`, `ANDROID`, `IOS`, `HAL`, `AUDIT` | Mỗi phiên tái hiện ít nhất một khoảng trống có thể kiểm chứng và bàn giao một bản vá nhỏ hoặc bằng chứng về điều kiện môi trường còn thiếu. Ưu tiên audit phụ thuộc R01 và mọi hồi quy ảnh hưởng P0. |
| 2. Tích hợp | Điều phối, sau đó các owner bị ảnh hưởng | Review và hợp nhất lần lượt. Nếu đổi C ABI, hợp nhất thay đổi tương thích của `CORE` trước, rồi để Android và iOS cập nhật base và chạy lại consumer. Chạy CI trên SHA sau tích hợp. HAL chạy thêm lab chuyên biệt. |
| 3. Nghiệm thu | Người giữ thiết bị, owner từng nền tảng, điều phối | Xác minh trên thiết bị được cấp quyền khi đủ điều kiện. Tổng hợp kết quả độc lập tại consumer, benchmark, kiểm tra giấy phép, build ký và các mục còn mở vào báo cáo. |

Nếu số phiên Cloud hạn chế, mở `HAL`, `AUDIT` và `CORE` trước. Android và iOS có thể chạy trong đợt sau. Khi chưa có thiết bị hoặc quyền ký, phiên nền tảng vẫn có thể sửa harness, chạy kiểm thử giả lập và chuẩn bị artifact cho người giữ thiết bị.

## Phân công và điều kiện nghiệm thu

| Phiên | Mục trong TASKS | Phạm vi sửa mặc định | Việc đầu tiên và tiêu chí bàn giao |
| --- | --- | --- | --- |
| `CORE` | H01, H05–H06, M02–M03 | `core/`, `tests/session_test.cpp`, CMake cấp repo, tài liệu C ABI riêng của phần thay đổi | So sánh hợp đồng plane và timestamp với bridge hiện tại. Chọn một thiếu hụt có tái hiện, ví dụ xác minh nguồn timestamp thực hoặc việc tái sử dụng buffer tại consumer. Nếu đổi ABI, công bố chữ ký, ownership và chiến lược tương thích trước. Bàn giao CTest Release và ASan/UBSan, kiểm tra bytes, layout, sequence, PTS và hành vi pause/recovery phù hợp với bản vá. |
| `ANDROID` | A01–A08, H07–H08, M01–M04 | `android/`, `tools/launch_avd.py` và fixture Android liên quan | Chọn một khoảng trống trong camera lifecycle hoặc xử lý frame và tái hiện trên APK kiểm thử độc lập. Chạy build, lint và instrumentation cho các API/ABI bị ảnh hưởng. Kiểm tra preview và đầu nhận YUV/JPEG hoặc MP4 theo tính năng, kèm PTS, kích thước, sequence và kết quả recovery. Người giữ Redmi xác nhận Camera1/CameraX, foreground preview hoặc gián đoạn thật bằng ADB khi thiết bị kết nối. |
| `IOS` | I01–I05, M01–M03 | `ios/` và fixture iOS liên quan | Chọn khoảng trống trong playback, adapter hoặc lifecycle. Chạy XCTest trên Simulator qua macOS, lưu `.xcresult` và build-for-testing arm64. Với phần camera thật, bàn giao cùng testcase BGRA/NV12 cho người giữ iPhone/iPad có provisioning, kèm kiểm tra timestamp, JPEG/MOV và restart. |
| `HAL` | H04 | `.github/workflows/cuttlefish-lab.yml`, `tools/check_camera_lab.py`, `tests/camera_lab_test.py` và `docs/CAMERA_HAL_INJECTION.md` | Đọc log bước boot và provider của run `46678394388`, rồi chọn một giả thuyết có thể kiểm tra trên ảnh AOSP được ủy quyền. Tách preflight, boot, provider, fixture và capture thành kết quả riêng. Chỉ nghiệm thu H04 khi ID dành riêng xuất hiện đúng provider, APK độc lập nhận YUV và JPEG từ fixture, có đối chứng vendor khi cần và xác nhận ID được dọn sau kiểm thử. [Lượt CI](https://github.com/defu2005/ACIT/actions/runs/46678394388) |
| `AUDIT` | R01, P01, D01 | Công cụ benchmark/soak, `docs/THIRD_PARTY_LICENSES.md` và ghi chú audit theo phạm vi | Đối chiếu dependency graph của APK camera test với các thành phần thực sự đóng gói và thông báo nguồn đúng phiên bản. Chọn một phần audit có thể hoàn thành trước khi thiết bị rảnh. Bàn giao inventory, bằng chứng license và đề xuất sửa cụ thể. Với P01, chạy cùng fixture, preset và thiết bị cho số liệu trước/sau. Ghi khoảng đo, FPS, jitter, độ trễ, bộ nhớ và nhiệt độ nếu đo được. |
| `INTEGRATION` | C01, D01 và các mục liên nền tảng | `.github/workflows/verification.yml`, `TASKS.md`, `docs/TEST_REPORT.md`, `docs/LIMITATIONS.md`, `docs/FINAL_REPORT.md`, `docs/technical-decisions.md` và các tài liệu tổng hợp cần cập nhật | Quản lý SHA, review, merge, CI và cập nhật trạng thái. Đối chiếu bốn công nghệ trên từng nền tảng với artifact và giới hạn thực. Giữ riêng kết quả simulator, unsigned device build, signed device runtime và signed release. |

Các đường dẫn trên xác định người chịu trách nhiệm sửa trong mỗi đợt. Nếu công việc cần tệp của phiên khác, báo người điều phối trước khi sửa. Thay đổi giấy phép đóng gói APK thuộc owner Android sau khi nhận inventory từ `AUDIT`. Mỗi thời điểm có một owner cho workflow CI chung, C ABI và mỗi thiết bị vật lý.

## Quy trình Git, CI và review

```mermaid
flowchart LR
    Base[SHA gốc của đợt] --> Lanes[Nhánh riêng của từng phiên]
    Lanes --> Review[Draft PR và bằng chứng]
    Review --> Merge[Điều phối hợp nhất từng PR]
    Merge --> CI[CI trên SHA tích hợp]
    CI --> Acceptance[Đối chiếu bằng chứng và cập nhật TASKS.md]
    Review --> Device[Người giữ thiết bị chạy bài được giao]
    Device --> Acceptance
    CI -->|Hồi quy| Lanes
```

1. **Mở phiên.** Cấp mã công việc, SHA gốc và nhóm tệp cho từng phiên. Mỗi phiên dùng checkout hoặc worktree riêng và nhánh `codex/acit-cloud-<ma>`. Nếu một mã cần nhiều PR nối tiếp, dùng hậu tố ngắn theo nội dung. Xác nhận `git rev-parse HEAD` và `git status --short --branch` trước khi sửa.
2. **Làm và bàn giao.** Đọc hướng dẫn repo và testcase hiện có, tái hiện, sửa, chạy kiểm tra liên quan và ghi bằng chứng. Commit nhỏ theo một mục nghiệm thu. Khi có quyền, push nhánh của phiên và mở draft PR vào `codex/acit-cross-platform`. Nếu runner thiếu quyền push hoặc PR, trả SHA cục bộ kèm patch hoặc diff để người điều phối nhập vào. Tránh force-push và cập nhật trực tiếp nhánh tích hợp từ phiên triển khai.
3. **Kiểm tra đúng môi trường.** Chạy lệnh sẵn có trong [hướng dẫn build](BUILD.md) và [kế hoạch test](TEST_PLAN.md). Workflow chung chạy khi push nhánh `codex/**` hoặc mở PR. Cloud thiếu KVM hoặc macOS thì dùng GitHub Actions tương ứng. Workflow lab hiện tự chạy khi `.github/workflows/cuttlefish-lab.yml` thay đổi trên nhánh tích hợp. Với HAL, yêu cầu chạy thủ công trên ref cần test khi workflow cho phép, hoặc dùng lượt chạy tích hợp. Ghi mode GPU, backend, SHA và kết quả từng bước. [CI chung](../.github/workflows/verification.yml) · [CI Cuttlefish](../.github/workflows/cuttlefish-lab.yml)
4. **Review và merge.** Người điều phối cùng owner nền tảng xem diff, kiểm tra tệp dùng chung và đối chiếu artifact với SHA của PR. Nếu nhánh tích hợp đổi phần mà PR phụ thuộc, merge nhánh tích hợp vào nhánh nhiệm vụ rồi chạy lại kiểm tra liên quan. Merge từng PR và xác nhận CI trên SHA tích hợp mới trước khi cập nhật nghiệm thu. Dùng revert commit thường khi cần hoàn tác. Một lỗi runtime độc lập giữ mục tương ứng ở trạng thái mở.
5. **Chuyển việc sang thiết bị.** Phiên Cloud bàn giao artifact kèm SHA-256, lệnh kiểm thử, cấu hình và tiêu chí. Người giữ thiết bị xác nhận đúng target trước khi chạy, giữ riêng APK và log của từng SHA. Với Redmi, dùng thiết bị đã được cho phép qua ADB và các quyền ứng dụng thông thường. Giữ cấu hình firmware, bootloader và bảo mật của máy. Với iOS, dùng máy đã provisioning. Giữ thông tin ký và định danh thiết bị ngoài PR. Phối hợp một phiên giữ thiết bị trong suốt bài soak để tránh tranh chấp cài APK hay camera.
6. **Chốt bằng chứng.** Với mỗi mục, ghi SHA, môi trường, lệnh, fixture, kết quả tại consumer, artifact và bước dọn dẹp. Phân biệt `IMPLEMENTED`, `BUILT`, `RUNTIME TESTED`, `VERIFIED` và `BENCHMARKED` theo phạm vi đã chạy. Ghi trạng thái `PARTIAL`, `BLOCKED`, `EXPERIMENTAL`, `UNTESTED` hoặc `UNSUPPORTED` kèm điều kiện còn thiếu. Soak 65 giây và lượt bị ngắt có kết quả riêng. Mốc 24 giờ cần báo cáo kết thúc và chuỗi checkpoint hợp lệ. [Benchmark](BENCHMARK.md) · [Báo cáo](TEST_REPORT.md)

## Lệnh khởi đầu

Trên Linux có CMake và FFmpeg, `CORE` có thể chạy Release CTest. `HAL` và `AUDIT` có thể chạy các bài kiểm tra collector trên host. Những bài này kiểm tra logic của verifier và collector. Bằng chứng camera và soak vật lý đến từ lượt chạy riêng.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host --parallel
ctest --test-dir build/host --output-on-failure
python3 tests/camera_lab_test.py
python3 tests/android_soak_evidence_test.py
```

`ANDROID` dùng SDK đã ghim theo hướng dẫn build và build cả app lẫn bộ kiểm thử độc lập. `IOS` dùng XcodeGen và lệnh XCTest với ID của Simulator có sẵn. Cả hai dùng runner CI tương ứng khi phiên Cloud thiếu môi trường. [Lệnh Android](BUILD.md#android) · [Lệnh iOS và XCTest](BUILD.md#ios) · [Lệnh kiểm thử camera lab](CAMERA_HAL_INJECTION.md)

## Prompt giao việc cho từng phiên

Sao chép mẫu sau rồi điền một dòng phân công từ bảng. Khi chuyển phiên, dùng SHA thực tế của nhánh tích hợp ở đầu đợt.

```text
Repo: defu2005/ACIT
Nhánh đích PR: codex/acit-cross-platform
SHA gốc đợt này: <SHA đầy đủ>
Mã phiên và mục TASKS.md: <mã phiên, ID>
Phạm vi tệp được sửa: <đường dẫn>
Một kết quả cần bàn giao: <khoảng trống, cách tái hiện, tiêu chí>
Phụ thuộc hoặc thiết bị được cấp: <CI, runner, thiết bị, owner>

Đọc TASKS.md, mục ứng với phiên trong docs/CLOUD_AGENT_GUIDE.md và các bằng chứng liên quan.
Kiểm tra SHA và tạo nhánh riêng. Tái hiện khoảng trống trước khi chọn bản sửa.
Giữ hành vi hiện có ngoài phạm vi. Dùng consumer kiểm thử thuộc dự án và bằng chứng phù hợp với môi trường.
Khi cần sửa C ABI, workflow chung hoặc tệp thuộc owner khác, ghi đề xuất để điều phối trước.
Tìm tùy chọn upstream phù hợp trước khi viết mới. Ghi revision và license nếu dùng lại mã.
Khi gặp blocker môi trường, ghi bước đã chạy, lỗi và việc còn làm được trong phiên.
Chạy kiểm thử theo hướng dẫn repo, commit và bàn giao draft PR hoặc patch với mẫu bên dưới.
```

## Mẫu bàn giao PR hoặc patch

```text
Phiên / TASK: <mã> / <ID>
SHA gốc / SHA kiểm thử: <SHA> / <SHA>
PR hoặc patch: <đường dẫn>
Tái hiện và thay đổi: <lỗi, tệp, hành vi sau sửa>
Môi trường: <OS, toolchain, target, API/ABI, chế độ giả lập hoặc máy thật>
Kiểm thử: <lệnh, fixture, kết quả, link log/artifact>
Nghiệm thu tại consumer: <layout, pixels, kích thước, sequence, timestamp theo phạm vi>
Giới hạn / blocker: <điều kiện còn thiếu và việc tiếp theo>
Đụng tệp dùng chung / phụ thuộc: <owner, PR hoặc SHA cần trước>
Quyết định kỹ thuật: <ghi chú để điều phối nhập vào docs/technical-decisions.md>
```
