package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 图片上传结果（论坛配图与头像上传共用，前端取 {@code url} 插入富文本）
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@Getter
@AllArgsConstructor
public class UploadResultVO {

    /**
     * 图片访问地址
     */
    private final String url;

    /**
     * 服务端生成的文件名
     */
    private final String fileName;
}
