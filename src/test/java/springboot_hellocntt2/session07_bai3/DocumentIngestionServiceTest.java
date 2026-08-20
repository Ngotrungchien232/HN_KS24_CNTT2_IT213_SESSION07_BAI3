package springboot_hellocntt2.session07_bai3;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DocumentIngestionServiceTest {

    private final DocumentIngestionService ingestionService = new DocumentIngestionService(null);

    @Test
    @DisplayName("Kiểm tra phân mảnh tài liệu CRM bảo toàn ngữ nghĩa điều khoản 7 ngày và sọc màn hình")
    void testIngestPreservesSemanticContext() {
        Resource resource = new ClassPathResource("crm-guideline.md");
        assertTrue(resource.exists(), "File crm-guideline.md phải tồn tại trong resources");

        List<Document> chunks = ingestionService.ingest(resource);

        assertNotNull(chunks);
        assertFalse(chunks.isEmpty(), "Danh sách chunks không được rỗng");

        System.out.println("=== CHUNKS GENERATED (" + chunks.size() + ") ===");
        for (int i = 0; i < chunks.size(); i++) {
            System.out.println("--- CHUNK #" + i + " ---");
            System.out.println(chunks.get(i).getText());
            System.out.println("Metadata: " + chunks.get(i).getMetadata());
        }

        boolean foundCompleteClause = chunks.stream().anyMatch(chunk -> {
            String text = chunk.getText().toLowerCase();
            return (text.contains("sọc màn hình") || text.contains("phần cứng") || text.contains("màn hình"))
                    && (text.contains("7 ngày") || text.contains("ngày thứ 8"))
                    && (text.contains("thay thế") || text.contains("bảo hành") || text.contains("đổi"));
        });

        assertTrue(foundCompleteClause,
                "Phải tồn tại ít nhất 1 chunk chứa trọn vẹn cả nguyên nhân và giải pháp");

        // Kiểm tra Metadata Enrichment
        for (Document chunk : chunks) {
            assertEquals("crm-guideline.md", chunk.getMetadata().get("source_filename"));
            assertEquals("CRM_WARRANTY_GUIDELINE", chunk.getMetadata().get("document_type"));
            assertNotNull(chunk.getMetadata().get("chunk_token_limit"));
        }
    }
}
