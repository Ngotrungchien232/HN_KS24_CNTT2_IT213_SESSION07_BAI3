# BÁO CÁO PHÂN TÍCH LỖI SAI VÀ HIỆN TƯỢNG MẤT MÁT NGỮ NGHĨA (SEMANTIC LOSS)

> **Dự án:** Hệ thống nạp tài liệu CRM Guideline vào Vector Database (Spring AI RAG System)  
> **Tài liệu nguồn:** Hướng dẫn quy trình bảo hành sản phẩm (~10,000 từ dạng Markdown)  
> **Thành phần phân tích:** `TokenTextSplitter` và cấu hình phân mảnh tài liệu (Chunking Strategy)

---

## 1. Phân Tích Lỗi Sai Cốt Lõi Trong Cấu Hình Ban Đầu

Đoạn mã ban đầu của lập trình viên:
```java
// Cấu hình ban đầu gặp lỗi
TokenTextSplitter splitter = new TokenTextSplitter(100, 0, 1, 1000, true);
List<Document> splitDocs = splitter.apply(rawDocs);
```

Chi tiết các tham số trong hàm khởi tạo `TokenTextSplitter(defaultChunkSize, minChunkSizeChars, minChunkLengthToEmbed, maxNumChunks, keepSeparator)`:
* `defaultChunkSize = 100`: Kích thước mỗi chunk chỉ tối đa **100 tokens**.
* `minChunkSizeChars = 0` (hoặc không thiết lập overlap / overlap = 0): Không có vùng gối đầu (overlap) giữa 2 chunk liên tiếp.
* `minChunkLengthToEmbed = 1`: Độ dài tối thiểu của chunk để nhúng embedding là 1 token.
* `maxNumChunks = 1000`: Giới hạn tối đa 1000 chunks.
* `keepSeparator = true`: Giữ lại ký tự phân tách.

---

### Bảng đối chiếu các sai lầm kỹ thuật chính:

| STT | Thành phần cấu hình | Giá trị cấu hình lỗi | Tác động tiêu cực đến hệ thống RAG |
| :--- | :--- | :--- | :--- |
| **1** | **Chunk Size quá nhỏ** | `100 tokens` (~ 60 - 75 từ tiếng Việt) | Làm phân mảnh một điều khoản chính sách hoàn chỉnh thành 3 - 4 mảnh rời rạc, làm mất tính toàn vẹn của mệnh đề "Điều kiện $\rightarrow$ Hành động xử lý". |
| **2** | **Không có Overlap** | `overlap = 0 tokens` | Gây đứt gãy ngữ nghĩa đột ngột tại ranh giới cắt. Các thực thể (Entities), mốc thời gian (Timeline) và điều kiện đi kèm bị chia cắt giữa 2 chunk độc lập. |
| **3** | **Bỏ qua cấu trúc Markdown** | Cắt thuần túy theo token | Tách rời các thẻ tiêu đề (`#`, `##`, `###`), danh sách liệt kê (`-`, `1.`) và bảng biểu chính sách (`Markdown Table`), làm mất ngữ cảnh phân cấp cha-con. |

---

## 2. Giải Thích Hiện Tượng Phân Mảnh Tại Ranh Giới Cắt (Boundary Chunking Issue)

Trong tài liệu chính sách bảo hành (CRM Guideline), mỗi quy định luôn là một **cấu trúc ngữ nghĩa phức hợp** bao gồm:
$$\text{Quy định} = \text{Đối tượng} + \text{Loại lỗi} + \text{Điều kiện thời gian} + \text{Biện pháp xử lý} + \text{Ngoại lệ}$$

### Mô phỏng trực quan hiện tượng cắt đứt ngữ cảnh:

Giả sử tài liệu gốc có đoạn văn bản chính sách bảo hành sau:
```text
"Quy định bảo hành màn hình điện thoại: Trường hợp thiết bị gặp lỗi phần cứng do nhà sản xuất (như sọc màn hình, chảy mực, điểm chết) trong vòng 7 ngày đầu kể từ ngày mua: Khách hàng được đổi mới 100% thiết bị nguyên seal. Trường hợp phát sinh lỗi sọc màn hình sau 7 ngày đến 30 ngày: Được tiếp nhận bảo hành thay thế màn hình chính hãng miễn phí trong 24 giờ làm việc, không áp dụng chính sách đổi máy mới."
```

Khi áp dụng `TokenTextSplitter(100, 0, 1, 1000, true)` với `chunkSize = 100` và `overlap = 0`:

```
+----------------------------------------------------------------------------------------------------+
| CHUNK A (Kích thước ~100 tokens, Overlap = 0)                                                      |
| "Quy định bảo hành màn hình điện thoại: Trường hợp thiết bị gặp lỗi phần cứng do nhà sản xuất     |
| (như sọc màn hình, chảy mực, điểm chết) trong vòng 7 ngày đầu kể từ ngày mua: Khách hàng           |
| được đổi mới 100% thiết bị nguyên seal. Trường hợp phát sinh lỗi sọc màn hình sau 7 ngày"           |
+----------------------------------------------------------------------------------------------------+
                                      ✂️ [ RANH GIỚI CẮT ĐỨT GÃY NGỮ NGHĨA ] ✂️
+----------------------------------------------------------------------------------------------------+
| CHUNK B (Kích thước ~100 tokens, Overlap = 0)                                                      |
| "đến 30 ngày: Được tiếp nhận bảo hành thay thế màn hình chính hãng miễn phí trong 24 giờ làm việc, |
| không áp dụng chính sách đổi máy mới. Khách hàng vui lòng xuất trình hóa đơn VAT khi gửi bảo hành."|
+----------------------------------------------------------------------------------------------------+
```

---

## 3. Hệ Quả Trong Toàn Bộ Chu Trình RAG (Retrieval-Augmented Generation)

### 3.1. Giai đoạn Vector Embedding & Truy vấn (Retrieval Phase)
* Người dùng đặt câu hỏi: *"Nếu thiết bị bị sọc màn hình sau 7 ngày mua thì được đổi mới hay sửa chữa?"*
* Embedding model chuyển đổi câu hỏi thành vector truy vấn $\vec{Q}$.
* Điểm tương đồng Cosine giữa $\vec{Q}$ và các chunk:
  * **Chunk A:** Chứa từ khóa *"sọc màn hình"*, *"đổi mới 100%"*, *"sau 7 ngày"* nhưng thiếu vế kết quả hành động của mốc "sau 7 ngày". Do đó, vector của Chunk A thiên về trường hợp "trong vòng 7 ngày được đổi mới".
  * **Chunk B:** Chứa kết quả *"Được tiếp nhận bảo hành thay thế màn hình chính hãng miễn phí... không áp dụng đổi máy mới"*, nhưng **hoàn toàn không chứa từ khóa "sọc màn hình"** và **mất mốc thời gian "sau 7 ngày"** (chỉ còn trơ trọi cụm từ *"đến 30 ngày"*).
* **Kết quả tìm kiếm:**
  * Điểm Cosine Similarity của Chunk B bị tụt giảm nghiêm trọng do thiếu chủ ngữ và điều kiện lỗi $\rightarrow$ Vector Database **loại bỏ Chunk B** khỏi top-$k$ kết quả liên quan.
  * Nếu chỉ Chunk A lọt vào top-$k$, hệ thống chỉ có dữ liệu về "7 ngày đầu đổi mới".

### 3.2. Giai đoạn Mô hình Ngôn ngữ Sinh Câu Trả Lời (Generation Phase)
* **Trường hợp 1 (Retrieval chỉ trả về Chunk A):**
  * LLM đọc thấy điều khoản đổi mới trong 7 ngày đầu, và thấy cụm từ "sau 7 ngày..." bị ngắt quãng.
  * LLM suy diễn sai lầm (Hallucination) và trả lời: *"Khách hàng được đổi mới thiết bị 100%"* $\rightarrow$ **Gây thiệt hại nghiêm trọng cho doanh nghiệp do tư vấn sai chính sách!**
* **Trường hợp 2 (Retrieval không tìm thấy chunk nào đạt ngưỡng điểm tương đồng):**
  * Hệ thống áp dụng ngưỡng similarity threshold (ví dụ $0.7$). Cả Chunk A và Chunk B đều có điểm số thấp.
  * Chatbot đưa ra câu trả lời rập khuôn: *"Tài liệu không đề cập đến thông tin này"* dù văn bản gốc 10,000 từ có quy định vô cùng chi tiết.

---

## 4. Tổng Kết Nguyên Nhân Gốc Rễ (Root Cause Summary)

1. **Thiếu Overlap (Overlap = 0):** Phá vỡ tính liên tục của văn bản tại các điểm cắt.
2. **Kích thước Chunk quá hạn hẹp (100 tokens):** Không đủ dung lượng ngữ cảnh để chứa một đơn vị nghiệp vụ (Business Rule Unit).
3. **Mất liên kết Header & Metadata:** Khiến các đoạn văn con bị tách rời khỏi tiêu đề mục cha (ví dụ: mất tiêu đề *"# Quy định đổi trả dòng máy Galaxy"* hoặc *"# Chính sách bảo hành màn hình"*).
