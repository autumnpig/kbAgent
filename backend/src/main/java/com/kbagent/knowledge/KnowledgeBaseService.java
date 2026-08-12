package com.kbagent.knowledge;

import com.kbagent.common.error.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class KnowledgeBaseService {

    private final KnowledgeBaseRepository repository;

    public KnowledgeBaseService(KnowledgeBaseRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public KnowledgeBaseRecord create(CreateKnowledgeBaseRequest request) {
        String id = UUID.randomUUID().toString();
        String name = request.name().trim();
        String description = request.description() == null ? null : request.description().trim();
        try {
            repository.insert(id, name, description);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(HttpStatus.CONFLICT, 40901, "已存在同名知识库");
        }
        return get(id);
    }

    public List<KnowledgeBaseRecord> list() {
        return repository.findAll();
    }

    public KnowledgeBaseRecord get(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, 40401, "知识库不存在"));
    }

    @Transactional
    public void delete(String id) {
        get(id);
        if (repository.countDocuments(id) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, 40902, "请先删除知识库中的文档");
        }
        if (repository.countSessions(id) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, 40906, "知识库已有会话记录，不能删除");
        }
        repository.delete(id);
    }
}
