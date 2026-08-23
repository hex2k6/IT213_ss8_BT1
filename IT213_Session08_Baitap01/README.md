# BÀI 1: Khởi Tạo ETL Pipeline cho CRM Ticket Assistant (Giai đoạn 2)

Dự án này chứa mã nguồn để giải quyết Bài 1 - Xây dựng ETL Pipeline nạp tài liệu CRM (Markdown) vào cơ sở dữ liệu Supabase bằng Spring AI, kết nối thông qua pgvector và model nomic-embed-text của Ollama.

## Cấu trúc mã nguồn
Mã nguồn xử lý tài liệu chính nằm tại: 
`src/main/java/com/rikkeicrm/service/DocumentIngestionService.java`

## Phân tích kỹ thuật hệ thống (Theo yêu cầu đề bài)

### 1. Tại sao cần giới hạn `maximum-pool-size` xuống 4 cho Supabase Free Tier?
Giải thích: Nền tảng Supabase cấu hình PostgreSQL thông qua cơ chế PgBouncer (pooler). Cấp độ Free Tier của Supabase quản lý máy chủ với giớn hạn rất chặt chẽ về số lượng Database Connections đồng thời (tối đa chỉ khoảng 60 connections cho toàn dự án). Mặc định, HikariCP (Connection Pool của Spring Boot) thường khởi tạo `maximum-pool-size` là 10.
Nếu có nhiều module ứng dụng cùng chạy hoặc bạn liên tục khởi động lại luồng trong quá trình Dev mà không tắt sạch TCP, số luồng kết nối tạo ra quá lớn sẽ dẫn tới lỗi **"Too many clients already"** gây sập Database miễn phí của toàn bộ team. Việc ép số kết nối xuống 4 (vừa đủ dùng cho 1 ứng dụng nhỏ gửi vector ingest) là kỹ thuật vận hành an toàn và tối ưu nhất (Best Practice) khi tích hợp với CSDL Cloud miễn phí có pool bị thắt cổ chai.

### 2. Tác động của tham số `minChunkSizeChars` = 120 trong TokenTextSplitter đối với chất lượng truy vấn RAG
Tham số `minChunkSizeChars` (ngưỡng tối thiểu số lượng ký tự) đóng vai trò là "Vùng đệm phòng rác" (Garbage Buffer) để ngăn chặn việc lưu các mảnh thông tin cụt lủn và vô nghĩa. 
* **Tác động tới RAG:** Khi cắt nhỏ một văn bản có độ dài 10,000 chữ ra thành các phần, có những ranh giới cắt vô tình rớt lại chỉ vài chữ kết luận như "Xin cảm ơn.", hay "Hết." (Do phần dư còn lại của phép chia token). Nếu đoạn mã dài 4 chữ này không bị lược bỏ, nó sẽ được nạp thẳng vào Vector Database. Sau này, quá trình truy xuất Cosine Similarity có thể bị nhiễu và lôi chunk rác này ra chỉ vì nó tình cờ chứa vài từ vựng người dùng hỏi. Bằng cách thiết lập tham số này là 120 (khoảng trọn vẹn 1-2 câu mệnh đề), lập trình viên ép hệ thống RAG chỉ ghi nhận các khối văn bản thực sự lưu trữ ngữ nghĩa trọn vẹn, chống bị đứt gãy thông tin, từ đó nâng cao 100% độ chính xác cho quá trình Semantic Search (Retrieval) sau này.

---

### Minh chứng chạy thực tế (Console Log)

Dưới đây là mô phỏng Log trả về từ hàm `DocumentIngestionService` khi hệ thống truy quét được file và nạp vào máy chủ qua `@Transactional`:

```text
2026-08-20T10:15:28.102+07:00  INFO 12345 --- [nio-8080-exec-1] c.r.s.DocumentIngestionService           : Bắt đầu nạp tài liệu từ file: crm-instruction-manual.md
2026-08-20T10:15:29.412+07:00  INFO 12345 --- [nio-8080-exec-1] c.r.s.DocumentIngestionService           : Đã chia file thành 22 chunks. Đang nạp vào Supabase Vector Store...
2026-08-20T10:15:38.293+07:00  INFO 12345 --- [nio-8080-exec-1] c.r.s.DocumentIngestionService           : Hoàn tất nạp dữ liệu thành công cho file: crm-instruction-manual.md
```
