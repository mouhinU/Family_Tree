package com.mouhin.family.tree.web.controller.user;

import com.mouhin.family.tree.application.service.BiographyApplicationService;
import com.mouhin.family.tree.application.service.FamilyApplicationService;
import com.mouhin.family.tree.application.service.FamilyGenerationApplicationService;
import com.mouhin.family.tree.application.service.FamilyMessageApplicationService;
import com.mouhin.family.tree.application.service.FamilyNodeApplicationService;
import com.mouhin.family.tree.application.service.FamilyOfferingApplicationService;
import com.mouhin.family.tree.application.service.FamilyRelationApplicationService;
import com.mouhin.family.tree.application.service.FamilySettingApplicationService;
import com.mouhin.family.tree.application.service.FamilyTreeApplicationService;
import com.mouhin.family.tree.application.service.FamilyUserNodeApplicationService;
import com.mouhin.family.tree.application.service.PlatformAdminApplicationService;
import com.mouhin.family.tree.application.service.PlatformSettingApplicationService;
import com.mouhin.family.tree.application.service.PhotoApplicationService;
import com.mouhin.family.tree.application.service.RegistrationApplicationService;
import com.mouhin.family.tree.application.service.SmsCodeApplicationService;
import com.mouhin.family.tree.application.service.UserAuthApplicationService;
import com.mouhin.family.tree.common.constant.FamilyTreeConsts;
import com.mouhin.family.tree.common.dto.ColorUpdateDTO;
import com.mouhin.family.tree.common.dto.FamilyNodeDTO;
import com.mouhin.family.tree.common.dto.FamilyRelationDTO;
import com.mouhin.family.tree.common.dto.OperatorContextDTO;
import com.mouhin.family.tree.web.config.GlobalExceptionHandler;
import com.mouhin.family.tree.web.controller.admin.AdminSettingController;
import com.mouhin.family.tree.web.storage.PhotoStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 请求体声明式校验测试：确认新补的 {@code @Valid} 真正触发 Bean Validation，
 * 且节点部分更新（不提交姓名）等宽松场景不被误判为非法请求。
 *
 * @author Family-Tree
 * @date 2026-12-04
 */
@ExtendWith(MockitoExtension.class)
class RequestBodyValidationTest {

    private static final Long FAMILY_ID = 7L;
    private static final Long USER_ID = 100L;
    private static final Long NODE_ID = 40L;
    private static final String OVER_50 = "名".repeat(51);

    @Mock
    private FamilyNodeApplicationService familyNodeApplicationService;

    @Mock
    private FamilyTreeApplicationService familyTreeApplicationService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PhotoApplicationService photoApplicationService;

    @Mock
    private PhotoStorage photoStorage;

    @Mock
    private FamilyMessageApplicationService familyMessageApplicationService;

    @Mock
    private FamilyOfferingApplicationService familyOfferingApplicationService;

    @Mock
    private BiographyApplicationService biographyApplicationService;

    @Mock
    private FamilyGenerationApplicationService familyGenerationApplicationService;

    @Mock
    private FamilyApplicationService familyApplicationService;

    @Mock
    private PlatformSettingApplicationService platformSettingApplicationService;

    @Mock
    private UserAuthApplicationService userAuthApplicationService;

    @Mock
    private FamilyUserNodeApplicationService familyUserNodeApplicationService;

    @Mock
    private FamilySettingApplicationService familySettingApplicationService;

    @Mock
    private PlatformAdminApplicationService platformAdminApplicationService;

    @Mock
    private SmsCodeApplicationService smsCodeApplicationService;

    @Mock
    private RegistrationApplicationService registrationApplicationService;

    @Mock
    private FamilyRelationApplicationService familyRelationApplicationService;

    private MockMvc nodeMockMvc;
    private MockMvc photoMockMvc;
    private MockMvc messageMockMvc;
    private MockMvc offeringMockMvc;
    private MockMvc biographyMockMvc;
    private MockMvc generationMockMvc;
    private MockMvc adminSettingMockMvc;
    private MockMvc authMockMvc;
    private MockMvc relationMockMvc;

    @BeforeEach
    void setUp() {
        nodeMockMvc = MockMvcBuilders.standaloneSetup(
                        new FamilyNodeController(familyNodeApplicationService, familyTreeApplicationService,
                                eventPublisher))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        photoMockMvc = MockMvcBuilders.standaloneSetup(new PhotoController(photoApplicationService, photoStorage))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        messageMockMvc = MockMvcBuilders.standaloneSetup(new FamilyMessageController(familyMessageApplicationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        offeringMockMvc = standalone(new FamilyOfferingController(familyOfferingApplicationService));
        biographyMockMvc = standalone(new BiographyController(biographyApplicationService));
        generationMockMvc = standalone(new FamilyGenerationController(familyGenerationApplicationService,
                familyApplicationService));
        adminSettingMockMvc = standalone(new AdminSettingController(platformSettingApplicationService));
        authMockMvc = standalone(new AuthController(userAuthApplicationService, familyApplicationService,
                familyUserNodeApplicationService, familySettingApplicationService, platformAdminApplicationService,
                smsCodeApplicationService, registrationApplicationService, eventPublisher));
        relationMockMvc = standalone(new FamilyRelationController(familyRelationApplicationService));
    }

    private MockMvc standalone(Object controller) {
        return MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void updateNodeOverLongNameRejectedBeforeService() throws Exception {
        nodeMockMvc.perform(put("/api/node").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":40,\"version\":1,\"name\":\"" + OVER_50 + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(containsString("姓名长度不能超过50个字符")));

        verifyNoInteractions(familyNodeApplicationService);
    }

    @Test
    void updateNodeWithoutNameStillAcceptedForPartialUpdate() throws Exception {
        FamilyNodeDTO updated = new FamilyNodeDTO();
        updated.setId(NODE_ID);
        updated.setName("张大爷");
        when(familyNodeApplicationService.updateNode(eq(FAMILY_ID), eq(USER_ID), any(), any(),
                any(FamilyNodeDTO.class))).thenReturn(updated);

        nodeMockMvc.perform(put("/api/node").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":40,\"version\":1,\"birthOrder\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.name").value("张大爷"));
    }

    @Test
    void addTagWithoutNodeRejectedBeforeService() throws Exception {
        photoMockMvc.perform(post("/api/photo/55/tags").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请选择要标记的族人")));

        verifyNoInteractions(photoApplicationService);
    }

    @Test
    void blankMessageRejectedBeforeService() throws Exception {
        messageMockMvc.perform(post("/api/message").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("留言内容不能为空")));

        verifyNoInteractions(familyMessageApplicationService);
    }

    @Test
    void messageOver500CharsRejectedBeforeService() throws Exception {
        messageMockMvc.perform(post("/api/message").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + "字".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("留言内容不能超过500字")));

        verifyNoInteractions(familyMessageApplicationService);
    }

    @Test
    void validMessageReachesService() throws Exception {
        messageMockMvc.perform(post("/api/message").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"新年快乐\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(familyMessageApplicationService).postMessage(eq(FAMILY_ID), eq(USER_ID), any(), any());
    }

    // ========== 第二批：批量上限 / 枚举与边界 / 具名请求体 ==========

    @Test
    void colorWithEmptyNodeListRejectedBeforeService() throws Exception {
        nodeMockMvc.perform(put("/api/node/color").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeIds\":[],\"colorLabel\":\"paternal\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请选择要标注颜色的族人")));

        verifyNoInteractions(familyNodeApplicationService);
    }

    @Test
    void colorBatchOverCapRejectedBeforeService() throws Exception {
        nodeMockMvc.perform(put("/api/node/color").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nodeIdsBatch(FamilyTreeConsts.MAX_BATCH_SIZE + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("单次标色的族人数量超出上限")));

        verifyNoInteractions(familyNodeApplicationService);
    }

    @Test
    void colorBlankLabelRejectedBeforeService() throws Exception {
        nodeMockMvc.perform(put("/api/node/color").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeIds\":[40],\"colorLabel\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请选择颜色标签")));

        verifyNoInteractions(familyNodeApplicationService);
    }

    @Test
    void colorValidPayloadReachesService() throws Exception {
        nodeMockMvc.perform(put("/api/node/color").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeIds\":[40],\"colorLabel\":\"paternal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(familyNodeApplicationService).updateColor(eq(FAMILY_ID),
                argThat(dto -> "paternal".equals(dto.getColorLabel())
                        && dto.getNodeIds().contains(NODE_ID)),
                argThat(operator -> USER_ID.equals(operator.getUserId())));
    }

    @Test
    void offeringWithoutNodeIdRejectedBeforeService() throws Exception {
        offeringMockMvc.perform(post("/api/offering").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"offeringType\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请选择要祭奠的先人")));

        verifyNoInteractions(familyOfferingApplicationService);
    }

    @Test
    void biographyOverRichTextLimitRejectedBeforeService() throws Exception {
        biographyMockMvc.perform(put("/api/biography/" + NODE_ID).session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"biography\":\"" + "字".repeat(20001) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("传记内容长度超出上限")));

        verifyNoInteractions(biographyApplicationService);
    }

    @Test
    void generationOutOfRangeElementRejectedBeforeService() throws Exception {
        generationMockMvc.perform(put("/api/generation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"generation\":0,\"name\":\"始\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("世代从第1世开始")));

        verifyNoInteractions(familyGenerationApplicationService);
    }

    @Test
    void generationWithoutGenerationRejectedBeforeService() throws Exception {
        generationMockMvc.perform(put("/api/generation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"name\":\"某世\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请填写世代")));

        verifyNoInteractions(familyGenerationApplicationService);
    }

    @Test
    void generationNameOverMaxLengthRejectedBeforeService() throws Exception {
        generationMockMvc.perform(put("/api/generation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"generation\":1,\"name\":\"" + "辈".repeat(51) + "\"}]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("辈分名称长度超出上限")));

        verifyNoInteractions(familyGenerationApplicationService);
    }

    @Test
    void generationValidBatchReachesService() throws Exception {
        generationMockMvc.perform(put("/api/generation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"generation\":1,\"name\":\"始\"},{\"generation\":2,\"name\":\"\"}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(familyGenerationApplicationService).saveGenerations(eq(FAMILY_ID), any());
    }

    @Test
    void generationLayoutBelowMinimumRejectedBeforeService() throws Exception {
        generationMockMvc.perform(put("/api/generation/layout").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cols\":0,\"rows\":5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("列数至少为1")));

        verifyNoInteractions(familyApplicationService);
    }

    @Test
    void platformSettingsWithNullMapRejectedBeforeService() throws Exception {
        adminSettingMockMvc.perform(put("/api/admin/platform-settings").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"settings\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("请填写要保存的配置项")));

        verifyNoInteractions(platformSettingApplicationService);
    }

    @Test
    void myNodeNumericBodyBindsNode() throws Exception {
        authMockMvc.perform(put("/api/auth/my-node").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":40}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(familyUserNodeApplicationService).bindMyNode(FAMILY_ID, USER_ID, NODE_ID);
    }

    @Test
    void myNodeNullBodyMeansUnbind() throws Exception {
        authMockMvc.perform(put("/api/auth/my-node").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(familyUserNodeApplicationService).bindMyNode(FAMILY_ID, USER_ID, null);
    }

    // ========== 第三批：残余三处 @Valid 的 null 容忍契约 ==========
    // 三处 DTO 刻意不声明 @NotNull（PUT 为部分更新、nodeId 为空即解绑），故用例须同时锁住
    // "缺字段仍放行"与"越界值被拦"两侧，否则任何日后补 @NotNull 的改动都会静默破坏前端。

    @Test
    void myNodeZeroIdRejectedBeforeService() throws Exception {
        authMockMvc.perform(put("/api/auth/my-node").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(containsString("族人编号无效")));

        verifyNoInteractions(familyUserNodeApplicationService);
    }

    @Test
    void relationOverLongEndTypeRejectedBeforeService() throws Exception {
        relationMockMvc.perform(put("/api/relation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":9,\"version\":1,\"endType\":\"" + "X".repeat(21) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value(containsString("婚姻终止方式长度超出上限")));

        verifyNoInteractions(familyRelationApplicationService);
    }

    @Test
    void relationPartialUpdateWithoutEndTypeReachesService() throws Exception {
        FamilyRelationDTO updated = new FamilyRelationDTO();
        updated.setId(9L);
        updated.setVersion(2);
        when(familyRelationApplicationService.updateRelation(eq(FAMILY_ID), eq(USER_ID), any(), any(),
                any(FamilyRelationDTO.class))).thenReturn(updated);

        relationMockMvc.perform(put("/api/relation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":9,\"version\":1,\"divorced\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.version").value(2));
    }

    @Test
    void relationCreateWithValidBodyReachesService() throws Exception {
        when(familyRelationApplicationService.createRelation(eq(FAMILY_ID), eq(USER_ID), any(), any(),
                any(FamilyRelationDTO.class))).thenReturn(77L);

        relationMockMvc.perform(post("/api/relation").session(loggedInSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromNodeId\":40,\"toNodeId\":41,\"relationType\":1,"
                                + "\"endType\":\"DIVORCED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.relationId").value(77));
    }

    private String nodeIdsBatch(int count) {
        StringBuilder sb = new StringBuilder("{\"nodeIds\":[");
        for (int i = 0; i < count; i++) {
            sb.append(i == 0 ? "" : ",").append(i + 1);
        }
        return sb.append("],\"colorLabel\":\"paternal\"}").toString();
    }

    private MockHttpSession loggedInSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(FamilyTreeConsts.SESSION_USER_ID, USER_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_FAMILY_ID, FAMILY_ID);
        session.setAttribute(FamilyTreeConsts.SESSION_USERNAME, "testUser");
        return session;
    }
}
