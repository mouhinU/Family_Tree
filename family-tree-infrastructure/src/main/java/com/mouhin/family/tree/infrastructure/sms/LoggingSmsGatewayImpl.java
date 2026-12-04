package com.mouhin.family.tree.infrastructure.sms;

import com.mouhin.family.tree.common.util.DesensitizeUtils;
import com.mouhin.family.tree.domain.gateway.SmsGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 日志模式短信网关（未接入阿里云时的回退实现）
 * <p>
 * aliyun.sms.enabled=false（或未配置）时激活：仅落一条 INFO 表明"本次走的是日志模式"，
 * 不产生任何外部调用与费用。验证码原文不入日志（红线 #5 禁止回显凭证），
 * 本地与端到端测试需要取码时读 Redis 键 {@code sms:code:<场景>:<手机号>}。
 *
 * @author Family-Tree
 * @date 2026-11-22
 */
@Component
@ConditionalOnProperty(name = "aliyun.sms.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingSmsGatewayImpl implements SmsGateway {

    private static final Logger logger = LoggerFactory.getLogger(LoggingSmsGatewayImpl.class);

    @Override
    public void sendVerificationCode(String phone, String code) {
        logger.info("SMS verification code issued without gateway [log mode, aliyun.sms.enabled=false]:"
                + " phone={}, codeLength={}", DesensitizeUtils.maskPhone(phone), code.length());
    }
}
