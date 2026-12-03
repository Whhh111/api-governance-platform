package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.BusinessException;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.KnowledgeArticle;
import com.gov.platform.mapper.KnowledgeArticleMapper;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/knowledge/articles")
public class KnowledgeController {
    private final KnowledgeArticleMapper mapper;

    public KnowledgeController(KnowledgeArticleMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping
    public Result<PageResult<KnowledgeArticle>> page(@RequestParam(defaultValue = "1") int current,
                                                     @RequestParam(defaultValue = "10") int size,
                                                     @RequestParam(defaultValue = "") String keyword) {
        var query = new LambdaQueryWrapper<KnowledgeArticle>()
                .like(StringUtils.hasText(keyword), KnowledgeArticle::getTitle, keyword.strip())
                .orderByDesc(KnowledgeArticle::getUpdatedAt)
                .orderByDesc(KnowledgeArticle::getId);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(Math.max(1, current),
                Math.max(1, Math.min(50, size))), query), article -> article));
    }

    @GetMapping("/{id}")
    public Result<KnowledgeArticle> detail(@PathVariable long id) {
        KnowledgeArticle article = mapper.selectOne(new LambdaQueryWrapper<KnowledgeArticle>()
                .select(KnowledgeArticle::getId, KnowledgeArticle::getTitle, KnowledgeArticle::getContent,
                        KnowledgeArticle::getEnabled, KnowledgeArticle::getRevision, KnowledgeArticle::getIndexedAt,
                        KnowledgeArticle::getUpdatedAt)
                .eq(KnowledgeArticle::getId, id));
        if (article == null) throw new BusinessException(404, "知识条目不存在");
        return Result.ok(article);
    }

    @PostMapping
    public Result<Long> create(@RequestBody Draft draft) {
        KnowledgeArticle article = new KnowledgeArticle();
        article.setTitle(title(draft));
        article.setContent(content(draft));
        article.setEnabled(1);
        article.setRevision(1);
        mapper.insert(article);
        return Result.ok(article.getId());
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable long id, @RequestBody Draft draft) {
        int count = mapper.update(null, revision(id, draft.revision())
                .set(KnowledgeArticle::getTitle, title(draft))
                .set(KnowledgeArticle::getContent, content(draft))
                .set(KnowledgeArticle::getIndexedAt, null));
        requireUpdated(count);
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    public Result<Void> status(@PathVariable long id, @RequestBody Status status) {
        requireUpdated(mapper.update(null, revision(id, status.revision())
                .set(KnowledgeArticle::getEnabled, status.enabled() ? 1 : 0)
                .set(KnowledgeArticle::getIndexedAt, null)));
        return Result.ok();
    }

    private static LambdaUpdateWrapper<KnowledgeArticle> revision(long id, Integer revision) {
        if (revision == null || revision < 1) throw new BusinessException("缺少条目版本");
        return new LambdaUpdateWrapper<KnowledgeArticle>()
                .eq(KnowledgeArticle::getId, id)
                .eq(KnowledgeArticle::getRevision, revision)
                .setSql("revision = revision + 1");
    }

    private static void requireUpdated(int count) {
        if (count != 1) throw new BusinessException(409, "知识条目已变化，请刷新后重试");
    }

    private static String title(Draft draft) {
        return requireText(draft.title(), 160, "标题");
    }

    private static String content(Draft draft) {
        return requireText(draft.content(), 10000, "正文");
    }

    private static String requireText(String value, int limit, String name) {
        if (!StringUtils.hasText(value) || value.strip().length() > limit) {
            throw new BusinessException(name + "长度应为 1 至 " + limit + " 字符");
        }
        return value.strip();
    }

    public record Draft(String title, String content, Integer revision) {}
    public record Status(boolean enabled, Integer revision) {}
}
