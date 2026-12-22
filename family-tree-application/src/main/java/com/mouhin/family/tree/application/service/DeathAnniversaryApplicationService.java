package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.service.DeathAnniversaryDomainService;
import lombok.Getter;
import lombok.Setter;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 忌日提醒应用服务
 *
 * @author Family-Tree
 * @date 2026-08-25
 */
@Service
public class DeathAnniversaryApplicationService {

    private final FamilyNodeRepository familyNodeRepository;
    private final DeathAnniversaryDomainService deathAnniversaryDomainService;
    private final FamilyNodeVisibilityApplicationService visibilityService;

    public DeathAnniversaryApplicationService(FamilyNodeRepository familyNodeRepository,
                                              DeathAnniversaryDomainService deathAnniversaryDomainService,
                                              FamilyNodeVisibilityApplicationService visibilityService) {
        this.familyNodeRepository = familyNodeRepository;
        this.deathAnniversaryDomainService = deathAnniversaryDomainService;
        this.visibilityService = visibilityService;
    }

    /**
     * 获取未来 N 天内的忌日提醒列表
     *
     * @param familyId 家族ID
     * @param userId   当前用户ID
     * @param days     提前天数（含今天）
     * @return 忌日提醒列表
     */
    public List<DeathAnniversaryDTO> getUpcoming(Long familyId, Long userId, int days) {
        Set<Long> visibleNodeIds = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        List<FamilyNode> deceasedNodes = familyNodeRepository.findDeceasedByFamilyId(familyId).stream()
                .filter(node -> visibleNodeIds == null || visibleNodeIds.contains(node.getId()))
                .toList();
        List<DeathAnniversaryDomainService.AnniversaryInfo> infos =
                deathAnniversaryDomainService.calculateUpcoming(deceasedNodes, days);

        return infos.stream().map(this::toDTO).toList();
    }

    private DeathAnniversaryDTO toDTO(DeathAnniversaryDomainService.AnniversaryInfo info) {
        DeathAnniversaryDTO dto = new DeathAnniversaryDTO();
        dto.setNodeId(info.getNodeId());
        dto.setName(info.getNodeName());
        dto.setDeathDate(info.getDeathDate() != null ? info.getDeathDate().toString() : null);
        dto.setDaysUntil((int) info.getDaysUntil());
        dto.setNextDate(info.getAnniversaryDate() != null
                ? info.getAnniversaryDate().toString() : null);
        dto.setLunarDeathDate(info.getLunarDeathDate());
        dto.setCalendarDesc(BirthCalendarEnum.descriptionOf(info.isLunarBased()));
        return dto;
    }

    /**
     * 忌日提醒 DTO
     */
    @Setter
    @Getter
    public static class DeathAnniversaryDTO {

        private Long nodeId;
        private String name;
        private String deathDate;
        private int daysUntil;

        /** 下一次忌日的阳历落点（阴历录入者逐年反算） */
        private String nextDate;

        /** 农历忌日串，由阳历真值推导 */
        private String lunarDeathDate;

        /** 本次重复口径（阳历/阴历） */
        private String calendarDesc;

    }
}
