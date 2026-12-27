package com.unionbigdata.teaching.vo;

import lombok.Data;

@Data
public class SkillPageQuery {
    private String keyword;
    /** all / public / private */
    private String filterType;

    /**按标签搜索*/
    private String tag;

    private Long pageNum;
    private Long pageSize;
}
