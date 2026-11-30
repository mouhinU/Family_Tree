package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.FamilyJoinDTO;
import com.mouhin.family.tree.common.dto.RegisterDTO;
import com.mouhin.family.tree.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 注册入族事务编排测试
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
class RegistrationApplicationServiceTest {

    private final UserAuthApplicationService userService = mock(UserAuthApplicationService.class);
    private final FamilyApplicationService familyService = mock(FamilyApplicationService.class);
    private final RegistrationApplicationService service = new RegistrationApplicationService(userService, familyService);

    @Test
    void registersWithoutInvite() {
        RegisterDTO dto = new RegisterDTO();
        when(userService.register(dto)).thenReturn(7L);

        assertEquals(7L, service.registerWithOptionalInvite(dto));

        verify(familyService, never()).joinFamily(any(), any());
    }

    @Test
    void joinsFamilyWhenInvitePresent() {
        RegisterDTO dto = new RegisterDTO();
        dto.setInviteCode("  ABC  ");
        when(userService.register(dto)).thenReturn(7L);

        assertEquals(7L, service.registerWithOptionalInvite(dto));

        verify(familyService).joinFamily(org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.argThat((FamilyJoinDTO join) -> "ABC".equals(join.getInviteCode())));
    }

    @Test
    void propagatesInviteFailureForTransactionRollback() throws NoSuchMethodException {
        RegisterDTO dto = new RegisterDTO();
        dto.setInviteCode("BAD");
        when(userService.register(dto)).thenReturn(7L);
        org.mockito.Mockito.doThrow(new BusinessException("邀请码无效")).when(familyService)
                .joinFamily(org.mockito.ArgumentMatchers.eq(7L), any());

        assertThrows(BusinessException.class, () -> service.registerWithOptionalInvite(dto));

        Transactional transactional = RegistrationApplicationService.class
                .getMethod("registerWithOptionalInvite", RegisterDTO.class)
                .getAnnotation(Transactional.class);
        assertEquals(Exception.class, transactional.rollbackFor()[0]);
    }
}
