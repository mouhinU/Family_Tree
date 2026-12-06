package com.mouhin.family.tree.web.config;

import com.mouhin.family.tree.application.service.FamilyNodeVisibilityApplicationService;
import com.mouhin.family.tree.application.service.FamilyTreeApplicationService;
import com.mouhin.family.tree.application.service.PhotoApplicationService;
import com.mouhin.family.tree.web.controller.user.FamilyTreeController;
import com.mouhin.family.tree.web.controller.user.PhotoController;
import com.mouhin.family.tree.web.storage.PhotoStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 畸形请求的 HTTP 契约测试：路径变量类型不匹配、请求体无法解析、上传请求形态错误（非 multipart / 缺部件）、
 * 缺必需查询参数、内容类型不被支持都必须落 4xx，而不是掉进 {@code GlobalExceptionHandler} 的兜底分支返回 500「系统内部错误」。
 * 走 standalone MockMvc 而非直接调用处理器，才能证明异常确实由 Spring 参数解析链抛出并被 advice 接住。
 *
 * @author Family-Tree
 * @date 2026-12-06
 */
@ExtendWith(MockitoExtension.class)
class MalformedRequestTest {

    @Mock
    private PhotoApplicationService photoApplicationService;

    @Mock
    private PhotoStorage photoStorage;

    @Mock
    private FamilyTreeApplicationService familyTreeApplicationService;

    @Mock
    private FamilyNodeVisibilityApplicationService visibilityApplicationService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PhotoController(photoApplicationService, photoStorage),
                        new FamilyTreeController(familyTreeApplicationService, visibilityApplicationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void nonNumericPathIdReturns400InsteadOf500() throws Exception {
        mockMvc.perform(delete("/api/photo/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求参数格式不正确"));

        verifyNoInteractions(photoApplicationService);
    }

    @Test
    void malformedJsonBodyReturns400InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/photo/11/tags")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求体格式不正确"));

        verifyNoInteractions(photoApplicationService);
    }

    @Test
    void uploadInvokedWithJsonBodyReturns400InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/photo/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请求不是有效的文件上传"));

        verifyNoInteractions(photoApplicationService);
    }

    @Test
    void multipartUploadWithoutFilePartReturns400InsteadOf500() throws Exception {
        mockMvc.perform(multipart("/api/photo/upload").param("title", "只有标题没有文件"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("缺少必需的上传文件"));

        verifyNoInteractions(photoApplicationService);
    }

    @Test
    void missingRequiredRequestParamReturns400InsteadOf500() throws Exception {
        mockMvc.perform(get("/api/tree/subtree"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("缺少必需的请求参数"));

        verifyNoInteractions(familyTreeApplicationService);
    }

    @Test
    void unsupportedContentTypeReturns415InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/photo/11/tags")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("nodeId=1"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value(415))
                .andExpect(jsonPath("$.message").value("请求内容类型不被支持"));

        verifyNoInteractions(photoApplicationService);
    }
}
