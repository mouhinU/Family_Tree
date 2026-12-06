package com.mouhin.family.tree.domain.entity;

import com.mouhin.family.tree.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 家族相册实体单元测试：锁定创建校验的边界——标题缺省归一、超长拦截与文件必填。
 *
 * @author Family-Tree
 * @date 2026-12-06
 */
class FamilyPhotoTest {

    @Test
    void validateForCreate_nullTitle_fallsBackToDefault() {
        FamilyPhoto photo = build(null);
        photo.validateForCreate();
        assertEquals(FamilyPhoto.DEFAULT_TITLE, photo.getTitle());
    }

    @Test
    void validateForCreate_blankTitle_fallsBackToDefault() {
        FamilyPhoto photo = build("   ");
        photo.validateForCreate();
        assertEquals(FamilyPhoto.DEFAULT_TITLE, photo.getTitle());
    }

    @Test
    void validateForCreate_overLongTitle_throws() {
        FamilyPhoto photo = build("长".repeat(FamilyPhoto.MAX_TITLE_LENGTH + 1));
        BusinessException error = assertThrows(BusinessException.class, photo::validateForCreate);
        assertEquals("照片标题不能超过100个字符", error.getMessage());
    }

    @Test
    void validateForCreate_overLongDescription_throws() {
        FamilyPhoto photo = build("全家福");
        photo.setDescription("述".repeat(FamilyPhoto.MAX_DESCRIPTION_LENGTH + 1));
        assertThrows(BusinessException.class, photo::validateForCreate);
    }

    @Test
    void validateForCreate_blankPhotoUrl_throws() {
        FamilyPhoto photo = build("全家福");
        photo.setPhotoUrl(" ");
        BusinessException error = assertThrows(BusinessException.class, photo::validateForCreate);
        assertEquals("照片文件不能为空", error.getMessage());
    }

    @Test
    void validateForCreate_titleMaxLengthBoundary_passes() {
        FamilyPhoto photo = build("题".repeat(FamilyPhoto.MAX_TITLE_LENGTH));
        photo.validateForCreate();
        assertEquals(FamilyPhoto.MAX_TITLE_LENGTH, photo.getTitle().length());
    }

    private FamilyPhoto build(String title) {
        FamilyPhoto photo = new FamilyPhoto();
        photo.setFamilyId(7L);
        photo.setUserId(100L);
        photo.setUsername("测试用户");
        photo.setTitle(title);
        photo.setPhotoUrl("/api/photo/7/20261206_a.png");
        return photo;
    }
}
