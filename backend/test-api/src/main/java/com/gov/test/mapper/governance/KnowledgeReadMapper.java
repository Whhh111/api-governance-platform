package com.gov.test.mapper.governance;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface KnowledgeReadMapper {
    List<Article> pending(@Param("model") String model);

    int saveIndex(@Param("id") long id, @Param("revision") int revision, @Param("model") String model);

    int resetIndex(@Param("model") String model);

    List<ArticleHeader> retired(@Param("model") String model);

    int markRetired(@Param("id") long id, @Param("revision") int revision, @Param("model") String model);

    List<ArticleHeader> activeHeaders(@Param("ids") List<Long> ids, @Param("model") String model);

    List<Article> searchKeywords(@Param("question") String question);

    record Article(long id, int revision, String title, String content) {}

    record ArticleHeader(long id, int revision, String title) {}
}
