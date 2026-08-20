package springboot_hellocntt2.session07_bai3;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service xử lý đọc và nạp tài liệu hướng dẫn quy trình bảo hành (CRM Guideline)
 * vào Vector Database với chiến lược phân mảnh (Chunking Strategy) tối ưu.
 */
@Slf4j
@Service
public class DocumentIngestionService {

    private final VectorStore vectorStore;

    // Cấu hình tham số Chunking tối ưu cho tài liệu CRM
    private static final int OPTIMAL_CHUNK_SIZE = 800;          // Đủ để bao quát trọn vẹn 1 điều khoản/quy trình
    private static final int MIN_CHUNK_SIZE_CHARS = 350;        // Giới hạn ký tự tối thiểu của một chunk hợp lệ
    private static final int MIN_CHUNK_LENGTH_TO_EMBED = 5;     // Độ dài tối thiểu (tokens) để nhúng vector
    private static final int MAX_NUM_CHUNKS = 10_000;           // Ngưỡng tối đa các chunk được sinh ra
    private static final boolean KEEP_SEPARATOR = true;         // Bảo toàn các ký tự phân tách và dấu câu

    @Autowired
    public DocumentIngestionService(@Autowired(required = false) VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Nạp và phân mảnh tài liệu Markdown vào VectorStore.
     *
     * @param resource Tài nguyên file Markdown (CRM Guideline)
     * @return Danh sách các Document chunks đã được tối ưu hóa
     */
    public List<Document> ingest(Resource resource) {
        log.info("Bắt đầu nạp và xử lý tài liệu: {}", resource.getFilename());

        // 1. Đọc tài liệu Markdown với cấu hình giữ nguyên định dạng phân cấp
        MarkdownDocumentReaderConfig readerConfig = MarkdownDocumentReaderConfig.builder()
                .withIncludeCodeBlock(true)
                .withIncludeBlockquote(true)
                .build();

        MarkdownDocumentReader reader = new MarkdownDocumentReader(resource, readerConfig);
        List<Document> rawDocs = reader.read();
        log.info("Đã đọc thành công {} tài liệu gốc từ file Markdown", rawDocs.size());

        // 2. Cấu hình bộ chia nhỏ văn bản (TokenTextSplitter) tối ưu
        // chunkSize = 800 tokens, minChunkSizeChars = 350 (tạo vùng overlap bảo toàn ngữ nghĩa tại ranh giới)
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(OPTIMAL_CHUNK_SIZE)
                .withMinChunkSizeChars(MIN_CHUNK_SIZE_CHARS)
                .withMinChunkLengthToEmbed(MIN_CHUNK_LENGTH_TO_EMBED)
                .withMaxNumChunks(MAX_NUM_CHUNKS)
                .withKeepSeparator(KEEP_SEPARATOR)
                .build();

        // 3. Thực hiện phân mảnh tài liệu
        List<Document> splitDocs = splitter.apply(rawDocs);
        log.info("Phân tách thành công thành {} chunks tối ưu ngữ nghĩa", splitDocs.size());

        // 4. Làm giàu Metadata (Metadata Enrichment) cho từng Chunk
        splitDocs.forEach(doc -> {
            doc.getMetadata().put("source_filename", resource.getFilename());
            doc.getMetadata().put("document_type", "CRM_WARRANTY_GUIDELINE");
            doc.getMetadata().put("chunk_token_limit", OPTIMAL_CHUNK_SIZE);
        });

        // 5. Lưu trữ các chunks vào Vector Database (nếu VectorStore khả dụng)
        if (vectorStore != null) {
            vectorStore.accept(splitDocs);
            log.info("Đã lưu {} chunks vào Vector Database thành công.", splitDocs.size());
        } else {
            log.warn("VectorStore chưa được cấu hình, bỏ qua bước lưu trữ vào Vector DB.");
        }

        return splitDocs;
    }
}
