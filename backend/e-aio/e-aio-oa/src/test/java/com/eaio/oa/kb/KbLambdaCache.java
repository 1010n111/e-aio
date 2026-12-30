package com.eaio.oa.kb;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;

final class KbLambdaCache {

    private KbLambdaCache() {
    }

    static void init() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Kb.class);
        TableInfoHelper.initTableInfo(assistant, KbCategory.class);
        TableInfoHelper.initTableInfo(assistant, KbArticle.class);
    }
}
