package com.mouhin.family.tree.application.service;

import com.mouhin.family.tree.common.dto.BirthdayReminderVO;
import com.mouhin.family.tree.common.enums.BirthCalendarEnum;
import com.mouhin.family.tree.domain.entity.FamilyNode;
import com.mouhin.family.tree.domain.repository.FamilyNodeRepository;
import com.mouhin.family.tree.domain.service.BirthdayReminderDomainService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 生日提醒应用服务
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
@Slf4j
@Service
public class BirthdayReminderApplicationService {

    private final FamilyNodeRepository familyNodeRepository;
    private final BirthdayReminderDomainService birthdayReminderDomainService;
    private final FamilyNodeVisibilityApplicationService visibilityService;

    public BirthdayReminderApplicationService(FamilyNodeRepository familyNodeRepository,
                                              BirthdayReminderDomainService birthdayReminderDomainService,
                                              FamilyNodeVisibilityApplicationService visibilityService) {
        this.familyNodeRepository = familyNodeRepository;
        this.birthdayReminderDomainService = birthdayReminderDomainService;
        this.visibilityService = visibilityService;
    }

    /**
     * 获取未来 N 天内过生日的在世成员列表
     *
     * @param familyId 家族ID
     * @param userId   当前用户ID
     * @param days     提前天数（含今天）
     * @return 生日提醒列表
     */
    public List<BirthdayReminderVO> getUpcoming(Long familyId, Long userId, int days) {
        Set<Long> visibleNodeIds = visibilityService.resolveDetailVisibleNodeIds(familyId, userId);
        List<FamilyNode> nodes = familyNodeRepository.findByFamilyId(familyId).stream()
                .filter(node -> visibleNodeIds == null || visibleNodeIds.contains(node.getId()))
                .toList();
        List<BirthdayReminderDomainService.BirthdayInfo> infos =
                birthdayReminderDomainService.calculateUpcoming(nodes, days);

        log.debug("家族 {} 未来 {} 天内生日成员数: {}", familyId, days, infos.size());
        return infos.stream().map(this::toVO).toList();
    }

    private BirthdayReminderVO toVO(BirthdayReminderDomainService.BirthdayInfo info) {
        BirthdayReminderVO vo = new BirthdayReminderVO();
        vo.setNodeId(info.getNodeId());
        vo.setName(info.getNodeName());
        vo.setBirthDate(info.getBirthDate() != null ? info.getBirthDate().toString() : null);
        vo.setAge(info.getAge());
        vo.setDaysUntil((int) info.getDaysUntil());
        vo.setNextDate(info.getNextDate() != null ? info.getNextDate().toString() : null);
        vo.setLunarBirthDate(info.getLunarBirthDate());
        vo.setCalendarDesc(BirthCalendarEnum.descriptionOf(info.isLunarBased()));
        return vo;
    }
}
