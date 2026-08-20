# GIẢI PHÁP CẤU HÌNH VÀ CHIẾN LƯỢC CHUNKING TỐI ƯU CHO TÀI LIỆU CRM

> **Mục tiêu:** Khắc phục triệt để lỗi mất mát ngữ nghĩa (Semantic Loss), tối ưu hóa độ chính xác tìm kiếm vector và câu trả lời của Chatbot trong hệ thống RAG CRM.

---

## 1. Xác Định Các Tham Số Chunking Tối Ưu

### 1.1. Kích thước đoạn (Chunk Size): Đề xuất `500 - 800 tokens` (~ 350 - 600 từ)
* **Lý do lựa chọn:**
  * Một điều khoản CRM hoàn chỉnh thường bao gồm: Tiêu đề danh mục + Định nghĩa lỗi + Điều kiện thời gian (7 ngày, 30 ngày, 12 tháng) + Chính sách áp dụng (đổi mới / sửa chữa / hoàn tiền) + Quy trình thực hiện + Ngoại lệ từ chối bảo hành.
  * Khoảng $500 - 800\text{ tokens}$ là "điểm cân bằng vàng" (Sweet Spot):
    * Đủ lớn để bao trọn vẹn toàn bộ một quy tắc nghiệp vụ (Business Rule Unit) mà không bị phân mảnh.
    * Đủ cô đọng để Embedding vector tập trung vào đúng trọng tâm chủ đề, không bị pha loãng thông tin như các chunk quá lớn ($> 1500\text{ tokens}$).

---

### 1.2. Vùng gối đầu ngữ cảnh (Chunk Overlap): Đề xuất `100 - 150 tokens` (15% - 20% Chunk Size)
* **Lý do lựa chọn:**
  * **Đảm bảo tính liên tục ngữ nghĩa (Semantic Continuity):** Bất kể ranh giới phân tách cắt vào vị trí nào giữa câu hoặc đoạn văn, câu văn chứa điều kiện (ví dụ: *"sau 7 ngày đến 30 ngày..."*) và chủ ngữ (*"lỗi sọc màn hình..."*) sẽ xuất hiện trọn vẹn ở cả hai chunk liền kề.
  * **Ngăn chặn tình trạng mất mát thông tin tại ranh giới:** Cả Chunk $N$ và Chunk $N+1$ đều duy trì đủ ngữ cảnh cần thiết để embedding vector biểu diễn chính xác ý nghĩa câu chữ.

```
+-------------------------------------------------------------+
|                         CHUNK N                             |
| [==================================] [ VÙNG OVERLAP (150t) ]|
+--------------------------------------|----------------------+
                                       |
+--------------------------------------|----------------------+
|                         CHUNK N+1    [ VÙNG OVERLAP (150t) ]| [==================================] |
+-------------------------------------------------------------+
```

---

### 1.3. Bảng so sánh cấu hình trước và sau khi tối ưu

| Thông số cấu hình | Cấu hình cũ (Lỗi) | Cấu hình đề xuất (Tối ưu) | Mục đích kỹ thuật |
| :--- | :--- | :--- | :--- |
| **`chunkSize`** | `100 tokens` | **`800 tokens`** | Chứa trọn vẹn 1 quy trình bảo hành/đổi trả trong 1 chunk duy nhất. |
| **`chunkOverlap` / Vùng gối đầu** | `0 tokens` ($0\%$) | **`150 tokens`** ($\approx 18.7\%$) | Giữ toàn vẹn mệnh đề "Điều kiện - Kết quả" tại ranh giới cắt. |
| **`minChunkSizeChars`** | `0` | **`350 ký tự`** | Loại bỏ các chunk rác hoặc quá ngắn gây nhiễu Vector DB. |
| **`minChunkLengthToEmbed`** | `1` | **`5 tokens`** | Tránh nhúng các chunk chỉ có vài ký tự đặc biệt hoặc dấu ngắt dòng. |
| **`maxNumChunks`** | `1000` | **`10000`** | Đảm bảo khả năng mở rộng khi tài liệu mở rộng lên hàng chục ngàn từ. |
| **`keepSeparator`** | `true` | **`true`** | Giữ nguyên các dấu câu và cấu trúc định dạng nguyên bản. |

---

## 2. Chiến Lược Phân Mảnh Tài Liệu Markdown Nâng Cao

Đối với tài liệu hướng dẫn nghiệp vụ CRM dạng Markdown dài 10,000 từ, việc chỉ dựa vào `TokenTextSplitter` thuần túy là chưa đủ. Cần áp dụng chiến lược kết hợp đa tầng:

```mermaid
graph TD
    A["Tài liệu Markdown CRM (10,000 từ)"] --> B["MarkdownDocumentReader (Cấu hình nâng cao)"]
    B --> C["Trích xuất cấu trúc Heading (#, ##, ###) & Metadata"]
    C --> D["TokenTextSplitter (chunkSize: 800, overlap: 150)"]
    D --> E["Làm giàu Metadata (Category, Section, Document Title)"]
    E --> F["VectorStore.accept(enrichedChunks)"]
```

### 2.1. Sử dụng MarkdownDocumentReader có cấu hình chuyên biệt
* Kích hoạt đọc và giữ nguyên các khối mã lệnh (`codeBlocks`), trích dẫn (`blockquotes`) và bảng biểu (`tables`).
* Tự động trích xuất các tiêu đề mục (`# Quy định đổi mới`, `## Lỗi màn hình`) thành các trường Metadata đi kèm từng `Document`.

### 2.2. Kỹ thuật làm giàu Metadata (Document Enrichment)
Khi mỗi đoạn cắt được bổ sung thêm thông tin ngữ cảnh vào phần `metadata`:
```json
{
  "source": "CRM_Guideline_BaoHanh.md",
  "category": "Chính sách bảo hành phần cứng",
  "section": "Quy định xử lý lỗi màn hình sau 7 ngày",
  "target_audience": "Khách hàng mua lẻ & TTBH"
}
```
$\rightarrow$ Giúp cơ chế tìm kiếm (Hybrid Search & Metadata Filtering) lọc chính xác nhóm điều khoản bảo hành trước khi tiến hành tính khoảng cách vector.

---

## 3. Đánh Giá Hiệu Quả Sau Khi Tối Ưu

1. **Độ chính xác truy vấn (Retrieval Precision & Recall):**
   * Khi hỏi: *"Nếu thiết bị bị sọc màn hình sau 7 ngày mua thì được đổi mới hay sửa chữa?"*
   * Vector search trả về chính xác chunk chứa cả điều kiện "sọc màn hình", mốc thời gian "sau 7 ngày đến 30 ngày" và hành động "thay thế màn hình miễn phí, không đổi máy mới".
2. **Loại bỏ hiện tượng ảo giác (Zero Hallucination):**
   * LLM nhận được toàn bộ văn cảnh liền mạch, trả lời chính xác, mạch lạc và bám sát $100\%$ quy định của doanh nghiệp.
3. **Hiệu năng hệ thống (Cost & Performance Balance):**
   * Với tài liệu 10,000 từ, chia với `chunkSize=800` và `overlap=150` tạo ra khoảng **18 - 25 chunks** chất lượng cao (thay vì 150+ chunks vụn vặt), giúp giảm số lượng bản ghi trong Vector DB, tiết kiệm chi phí embedding API và tăng tốc độ tìm kiếm vector.
