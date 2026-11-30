package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.ForumApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.exception.BusinessException;
import com.mouhin.family.tree.web.config.GlobalExceptionHandler;
import com.mouhin.family.tree.web.storage.PhotoStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 论坛配图上传控制器测试：覆盖家族作用域路径、存储异常与全局业务异常处理。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@ExtendWith(MockitoExtension.class)
class ForumControllerTest {

    private static final Long FAMILY_ID = 7L;
    private static final Long USER_ID = 100L;
    private static final String FILE_NAME = "100_server-name.png";

    @Mock
    private ForumApplicationService forumApplicationService;

    @Mock
    private PhotoStorage photoStorage;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ForumController(forumApplicationService, photoStorage))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void uploadImageStoresInSessionFamilyAndReturnsFamilyScopedUrl() throws Exception {
        MockHttpSession session = loggedInSession();
        when(photoStorage.store(any(), any(), any())).thenReturn(FILE_NAME);
        when(photoStorage.urlOf(FAMILY_ID, FILE_NAME)).thenReturn("/api/photo/7/" + FILE_NAME);

        mockMvc.perform(multipart("/api/forum/upload-image")
                        .file(new MockMultipartFile("file", "client.png", "image/png", new byte[3]))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.url").value("/api/photo/7/" + FILE_NAME))
                .andExpect(jsonPath("$.data.fileName").value(FILE_NAME));

        verify(photoStorage).store(eq(FAMILY_ID), eq(USER_ID), any());
    }

    @Test
    void uploadImageLeavesBusinessExceptionToGlobalHandler() throws Exception {
        when(photoStorage.store(any(), any(), any())).thenThrow(new BusinessException("图片文件损坏或格式不支持"));

        mockMvc.perform(multipart("/api/forum/upload-image")
                        .file(new MockMultipartFile("file", "bad.png", "image/png", new byte[3]))
                        .session(loggedInSession()))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("图片文件损坏或格式不支持"));
    }

    @Test
    void uploadImageConvertsIOExceptionToFailureResponse() throws Exception {
        when(photoStorage.store(any(), any(), any())).thenThrow(new IOException("disk full"));

        mockMvc.perform(multipart("/api/forum/upload-image")
                        .file(new MockMultipartFile("file", "a.png", "image/png", new byte[3]))
                        .session(loggedInSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("上传失败"));
    }

    @Test
    void uploadImageWithoutFamilyDoesNotWriteFile() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);

        mockMvc.perform(multipart("/api/forum/upload-image")
                        .file(new MockMultipartFile("file", "a.png", "image/png", new byte[3]))
                        .session(session))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请先加入或创建家族"));

        verifyNoInteractions(photoStorage);
    }

    private MockHttpSession loggedInSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_FAMILY_ID, FAMILY_ID);
        return session;
    }
}
