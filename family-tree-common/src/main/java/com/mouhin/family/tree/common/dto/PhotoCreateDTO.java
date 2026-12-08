package com.mouhin.family.tree.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 照片上传入参契约（图片文件已由存储层落盘，此处只承载元数据）
 *
 * @author Family-Tree
 * @date 2026-12-08
 */
@Getter
@AllArgsConstructor
public class PhotoCreateDTO {

    /**
     * 照片标题，可为空（空值由领域层默认标题兜底）
     */
    private final String title;

    /**
     * 照片描述，可为空
     */
    private final String description;

    /**
     * 照片访问地址（由存储层按家族子目录生成）
     */
    private final String photoUrl;
}
