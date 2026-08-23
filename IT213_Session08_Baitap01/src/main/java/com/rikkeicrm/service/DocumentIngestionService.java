package com.rikkeicrm.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);
    
    // Yêu cầu: Sử dụng Constructor Injection thay vì @Autowired field injection.
    private final VectorStore vectorStore;

    public DocumentIngestionService(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    // Yêu cầu: Bổ sung annotation @Transactional để đảm bảo tính nhất quán khi ghi dữ liệu.
    @Transactional
    public void ingest(Resource resource) {
        // Yêu cầu: Xử lý ngoại lệ với try-catch và SLF4J
        try {
            if (resource == null || !resource.exists()) {
                log.error("File tài liệu không tồn tại hoặc bị lỗi định dạng: {}", 
                          (resource != null ? resource.getFilename() : "null"));
                return;
            }
            
            log.info("Bắt đầu nạp tài liệu từ file: {}", resource.getFilename());

            // 1. Sử dụng MarkdownDocumentReader để đọc tài liệu
            MarkdownDocumentReader reader = new MarkdownDocumentReader(resource);
            List<Document> rawDocs = reader.get(); 

            // 2. Bổ sung metadata động (category, source_file)
            for (Document doc : rawDocs) {
                doc.getMetadata().put("category", "CRM Guideline");
                doc.getMetadata().put("source_file", resource.getFilename());
            }

            // 3. Sử dụng TokenTextSplitter (chunkSize = 600, minChunkSizeChars = 120, maxTokens = 10000)
            // (tham số thứ 3 là minChunkLengthToEmbed mặc định là 5, thứ 4 là maxNumChunks, thứ 5 là keepSeparator)
            TokenTextSplitter splitter = new TokenTextSplitter(600, 120, 5, 10000, true);
            List<Document> splitDocs = splitter.apply(rawDocs);
            
            log.info("Đã chia file thành {} chunks. Đang nạp vào Supabase Vector Store...", splitDocs.size());

            // 4. Lưu vào VectorStore
            vectorStore.accept(splitDocs);
            
            log.info("Hoàn tất nạp dữ liệu thành công cho file: {}", resource.getFilename());
            
        } catch (Exception e) {
            log.error("Xảy ra lỗi trong quá trình nạp tài liệu CRM: {}", e.getMessage(), e);
            throw new RuntimeException("Cảnh báo: Lỗi nhập dữ liệu ETL CRM", e);
        }
    }
}
