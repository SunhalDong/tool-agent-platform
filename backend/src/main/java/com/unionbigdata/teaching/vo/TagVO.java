package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 标签出参。 */
@Data
@Schema(description = "标签信息")
public class TagVO {

    private Long id;
    private String name;

}
