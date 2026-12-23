/**
 * 族谱前端 - 生日提醒模块
 * 未来 N 天内过生日的在世成员列表。
 *
 * @author Family-Tree
 * @date 2026-08-30
 */
(function () {
    'use strict';

    var FT = window.FT;

    async function showBirthdayModal() {
        var res = await FT.api('/api/birthday?days=30');
        if (res.code !== 200) { FT.toast(res.message || '加载失败'); return; }
        var list = res.data || [];

        var html = '<h3 style="margin-bottom:10px;">生日提醒 <small style="color:#999;font-weight:normal;">未来30天</small></h3>';
        if (list.length === 0) {
            html += '<p style="color:#999;padding:20px 0;text-align:center;">未来30天内没有过生日的成员</p>';
        } else {
            html += '<div class="birthday-list">' +
                '<div class="birthday-row birthday-head">' +
                '<span class="birthday-name">姓名</span>' +
                '<span class="birthday-lunar">农历生日</span>' +
                '<span class="birthday-next">下次生日</span>' +
                '<span class="birthday-age">将满</span>' +
                '<span class="birthday-days">倒计时</span>' +
                '</div>';
            list.forEach(function (item) {
                var soon = item.daysUntil <= 3 ? ' birthday-soon' : '';
                var dayText = item.daysUntil === 0 ? '今天 🎂' : (item.daysUntil + ' 天后');
                var repeat = item.calendarDesc === '阴历' ? '<span class="birthday-repeat">· 阴历</span>' : '';
                html += '<div class="birthday-row">' +
                    '<span class="birthday-name' + soon + '">' + FT.escapeHtml(item.name) + '</span>' +
                    '<span class="birthday-lunar">' + FT.escapeHtml(item.lunarBirthDate || '') + '</span>' +
                    '<span class="birthday-next">' + FT.escapeHtml(item.nextDate || item.birthDate || '') + repeat + '</span>' +
                    '<span class="birthday-age">' + (item.age != null ? item.age + ' 岁' : '—') + '</span>' +
                    '<span class="birthday-days' + soon + '">' + dayText + '</span>' +
                    '</div>';
            });
            html += '</div>';
        }
        html += '<div class="modal-actions"><button class="btn-cancel" data-close-modal>关闭</button></div>';
        FT.showModal(html, 'modal-wide');
    }

    FT.showBirthdayModal = showBirthdayModal;
})();
