package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.FamilyJoinDTO;
import com.mouhin.family.tree.common.dto.RegisterDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 注册与邀请入族事务编排
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
@Service
public class RegistrationApplicationService {

    private final UserAuthApplicationService userAuthApplicationService;
    private final FamilyApplicationService familyApplicationService;

    public RegistrationApplicationService(UserAuthApplicationService userAuthApplicationService,
                                          FamilyApplicationService familyApplicationService) {
        this.userAuthApplicationService = userAuthApplicationService;
        this.familyApplicationService = familyApplicationService;
    }

    /**
     * 在一个事务内完成注册和可选的邀请入族
     *
     * @param dto 注册请求
     * @return 新用户ID
     */
    @Transactional(rollbackFor = Exception.class)
    public Long registerWithOptionalInvite(RegisterDTO dto) {
        Long userId = userAuthApplicationService.register(dto);
        if (dto.getInviteCode() != null && !dto.getInviteCode().isBlank()) {
            FamilyJoinDTO joinDTO = new FamilyJoinDTO();
            joinDTO.setInviteCode(dto.getInviteCode().trim());
            familyApplicationService.joinFamily(userId, joinDTO);
        }
        return userId;
    }
}
