/**
 * 后端菜单下发、响应式溢出与动作分派
 *
 * @author Family-Tree
 * @date 2026-11-29
 */
(function () {
    'use strict';

    const FT = window.FT;
    const MOBILE_QUERY = '(max-width: 768px), (orientation: landscape) and (max-height: 480px) and (hover: none) and (pointer: coarse)';
    const BOTTOM_COUNT = 3;
    const SAFETY_WIDTH = 16;
    const ICONS = {
        timeline: '<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>',
        relation: '<path d="M16 3h5v5"/><path d="M8 3H3v5"/><path d="M12 22v-8.5"/><path d="M3 8l9-5 9 5"/><path d="M3 16l9 5 9-5"/>',
        message: '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/>',
        profile: '<path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
        switch: '<path d="M8 3H5a2 2 0 0 0-2 2v3m18 0V5a2 2 0 0 0-2-2h-3m0 18h3a2 2 0 0 0 2-2v-3M3 16v3a2 2 0 0 0 2 2h3"/>',
        generation: '<path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
        family: '<path d="M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/>',
        home: '<path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/><polyline points="9 22 9 12 15 12 15 22"/>',
        portal: '<path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/>',
        invite: '<path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="8.5" cy="7" r="4"/><path d="M20 8v6M17 11h6"/>',
        calendar: '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v6M8 2v6M3 10h18"/>',
        birthday: '<path d="M20 21v-8a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8M4 16s2-1 4 0 4 2 4 2 2-2 4-2 4 1 4 1M2 21h20M7 8v3M12 8v3M17 8v3"/>',
        heart: '<path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54z"/>',
        album: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8.5" cy="8.5" r="1.5"/><polyline points="21 15 16 10 5 21"/>',
        forum: '<path d="M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7A8.4 8.4 0 0 1 4 11.5 8.5 8.5 0 0 1 8.7 4a8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z"/>',
        chat: '<path d="M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z"/><polyline points="22 6 12 13 2 6"/>',
        event: '<path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M23 21v-2a4 4 0 0 0-3-3.87"/>',
        export: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><path d="M12 15V3"/>',
        import: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="17 8 12 3 7 8"/><path d="M12 3v15"/>',
        log: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><path d="M8 13h8M8 17h8"/>',
        add: '<path d="M12 5v14M5 12h14"/>',
        admin: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="M12 11v6"/>',
        more: '<circle cx="12" cy="5" r="1.5"/><circle cx="12" cy="12" r="1.5"/><circle cx="12" cy="19" r="1.5"/>'
    };
    const ACTIONS = {
        TIMELINE: function () { FT.showTimelineModal(); },
        RELATION_PATH: function () { FT.showRelationPathModal(); },
        MESSAGE: function () { FT.showMessageModal(); },
        PROFILE: function () { FT.showProfileModal(); },
        FAMILY_SWITCH: function () { FT.showFamilySwitcherModal(); },
        GENERATION: function () { FT.showGenerationModal(); },
        FAMILY: function () { FT.showFamilyModal(); },
        HOME: function () { window.location.href = '/home'; },
        FAMILY_PORTAL: function () { window.location.href = '/portal.html'; },
        INVITE: function () { FT.showInviteModal(); },
        DEATH_ANNIVERSARY: function () { FT.showDeathAnniversaryModal(); },
        BIRTHDAY: function () { FT.showBirthdayModal(); },
        ANNIVERSARY: function () { FT.showAnniversaryModal(); },
        ALBUM: function () { FT.showAlbumModal(); },
        FORUM: function () { FT.showForumModal(); },
        CHAT: function () { FT.showChatModal(); },
        EVENT: function () { FT.showEventModal(); },
        EXPORT_PDF: function () { FT.exportToPdf(); },
        GEDCOM_EXPORT: function () { FT.exportGedcom(); },
        GEDCOM_IMPORT: function () { FT.showGedcomImportModal(); },
        OPERATION_LOG: function () { FT.showOperationLogModal(); },
        ADD_ROOT: function () { FT.showNodeModal('添加始祖', {}); },
        ADMIN: function () { window.location.href = '/admin.html'; }
    };

    let items = [];
    let widths = [];
    let moreWidth = 0;
    let resizeFrame = 0;
    let elements = null;
    let eventsBound = false;

    function iconMarkup(name, size) {
        var path = ICONS[name] || ICONS.more;
        return '<svg width="' + size + '" height="' + size + '" viewBox="0 0 24 24" fill="none" '
            + 'stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" '
            + 'aria-hidden="true">' + path + '</svg>';
    }

    function createMenuItem(menu, surface) {
        var item = document.createElement('button');
        item.type = 'button';
        item.className = surface === 'header' ? 'btn-sm header-menu-item'
            : surface === 'more' ? 'header-more-item'
                : surface === 'bottom' ? 'bottom-nav-item' : 'drawer-nav-item';
        item.dataset.menuKey = menu.menuKey;
        item.title = menu.title;
        if (surface === 'header') {
            item.textContent = menu.title;
        } else {
            item.innerHTML = iconMarkup(menu.icon, surface === 'bottom' ? 22 : surface === 'more' ? 16 : 20);
            var label = document.createElement('span');
            label.textContent = menu.title;
            item.appendChild(label);
        }
        return item;
    }

    function renderSurfaces() {
        elements.headerMenu.replaceChildren();
        elements.moreDropdown.replaceChildren();
        elements.drawerMenu.replaceChildren();
        elements.bottomItems.replaceChildren();
        items.forEach(function (menu) {
            elements.headerMenu.appendChild(createMenuItem(menu, 'header'));
            elements.moreDropdown.appendChild(createMenuItem(menu, 'more'));
            elements.drawerMenu.appendChild(createMenuItem(menu, 'drawer'));
        });
        items.slice(0, BOTTOM_COUNT).forEach(function (menu) {
            elements.bottomItems.appendChild(createMenuItem(menu, 'bottom'));
        });
        measureWidths();
        layoutDesktop();
    }

    function measureWidths() {
        var meter = document.createElement('div');
        meter.className = 'menu-measure';
        items.forEach(function (menu) {
            meter.appendChild(createMenuItem(menu, 'header'));
        });
        document.body.appendChild(meter);
        widths = Array.from(meter.children).map(function (item) {
            return Math.ceil(item.getBoundingClientRect().width);
        });
        meter.remove();
        elements.moreWrap.hidden = false;
        moreWidth = Math.ceil(elements.moreWrap.getBoundingClientRect().width);
        elements.moreWrap.hidden = true;
    }

    function prefixWidth(count) {
        var total = 0;
        for (var index = 0; index < count; index++) {
            total += widths[index];
        }
        if (count > 1) {
            total += (count - 1) * menuGap(elements.headerMenu);
        }
        return total;
    }

    function menuGap(element) {
        return parseFloat(window.getComputedStyle(element).columnGap) || 0;
    }

    function layoutDesktop() {
        if (!elements || !elements.headerMenu) {
            return;
        }
        closeMore();
        if (window.matchMedia(MOBILE_QUERY).matches || items.length === 0) {
            Array.from(elements.headerMenu.children).forEach(function (item) { item.hidden = true; });
            Array.from(elements.moreDropdown.children).forEach(function (item) { item.hidden = true; });
            elements.moreWrap.hidden = true;
            return;
        }
        var headerStyle = window.getComputedStyle(elements.header);
        var contentWidth = elements.header.clientWidth - parseFloat(headerStyle.paddingLeft)
            - parseFloat(headerStyle.paddingRight);
        var headerGap = menuGap(elements.header);
        var actionGap = menuGap(elements.headerActions);
        var actionsWidth = elements.headerActions.getBoundingClientRect().width;
        if (!elements.moreWrap.hidden) {
            actionsWidth -= moreWidth + actionGap;
        }
        var identityAndMenuWidth = contentWidth - elements.headerSearch.getBoundingClientRect().width
            - actionsWidth - headerGap * 2;
        var available = identityAndMenuWidth - elements.headerIdentity.getBoundingClientRect().width
            - menuGap(elements.headerLeft) - SAFETY_WIDTH;
        var count = items.length;
        var overflow = prefixWidth(count) > available;
        if (overflow) {
            available -= moreWidth + actionGap;
            count = 0;
            while (count < items.length && prefixWidth(count + 1) <= available) {
                count++;
            }
        }
        Array.from(elements.headerMenu.children).forEach(function (item, index) {
            item.hidden = index >= count;
        });
        Array.from(elements.moreDropdown.children).forEach(function (item, index) {
            item.hidden = index < count;
        });
        elements.moreWrap.hidden = !overflow;
        elements.moreWrap.dataset.overflowCount = String(items.length - count);
    }

    function scheduleLayout() {
        if (resizeFrame) {
            window.cancelAnimationFrame(resizeFrame);
        }
        resizeFrame = window.requestAnimationFrame(function () {
            resizeFrame = 0;
            layoutDesktop();
        });
    }

    function closeMore() {
        if (!elements) {
            return;
        }
        elements.moreDropdown.hidden = true;
        elements.moreButton.setAttribute('aria-expanded', 'false');
    }

    function closeDrawer() {
        window.dispatchEvent(new Event('ft:menu-close-drawer'));
    }

    function setActiveBottomNav(item) {
        elements.bottomItems.querySelectorAll('.bottom-nav-item').forEach(function (candidate) {
            candidate.classList.remove('active');
        });
        elements.bottomMore.classList.remove('active');
        item.classList.add('active');
    }

    function handleMenuClick(event) {
        var item = event.target.closest('[data-menu-key]');
        if (!item || item.hidden) {
            return;
        }
        var action = ACTIONS[item.dataset.menuKey];
        if (!action) {
            return;
        }
        closeMore();
        closeDrawer();
        if (elements.bottomItems.contains(item)) {
            setActiveBottomNav(item);
        }
        action();
    }

    function bindDelegation() {
        elements.headerMenu.addEventListener('click', handleMenuClick);
        elements.moreDropdown.addEventListener('click', handleMenuClick);
        elements.drawerMenu.addEventListener('click', handleMenuClick);
        elements.bottomItems.addEventListener('click', handleMenuClick);
        elements.moreButton.addEventListener('click', function (event) {
            event.stopPropagation();
            var willOpen = elements.moreDropdown.hidden;
            elements.moreDropdown.hidden = !willOpen;
            elements.moreButton.setAttribute('aria-expanded', String(willOpen));
        });
        elements.moreDropdown.addEventListener('click', function (event) {
            event.stopPropagation();
        });
        elements.bottomMore.addEventListener('click', function () {
            setActiveBottomNav(this);
            window.dispatchEvent(new Event('ft:menu-open-drawer'));
        });
        document.addEventListener('click', function (event) {
            if (!elements.moreWrap.contains(event.target)) {
                closeMore();
            }
        });
        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape') {
                closeMore();
                closeDrawer();
            }
        });
        elements.headerSearch.addEventListener('focusin', scheduleLayout);
        elements.headerSearch.addEventListener('focusout', scheduleLayout);
        elements.headerSearch.addEventListener('transitionend', function (event) {
            if (event.propertyName === 'width') {
                scheduleLayout();
            }
        });
        window.addEventListener('resize', scheduleLayout);
    }

    async function init() {
        elements = {
            header: document.querySelector('.app-header'),
            headerLeft: document.querySelector('.header-left'),
            headerIdentity: document.querySelector('.header-identity'),
            headerMenu: document.getElementById('header-menu'),
            headerSearch: document.querySelector('.header-search'),
            headerActions: document.querySelector('.header-actions'),
            moreWrap: document.getElementById('header-more-wrap'),
            moreButton: document.getElementById('btn-more'),
            moreDropdown: document.getElementById('header-more-dropdown'),
            drawerMenu: document.getElementById('drawer-menu'),
            bottomItems: document.getElementById('bottom-nav-items'),
            bottomMore: document.getElementById('bottom-nav-more')
        };
        if (!elements.headerMenu || !elements.drawerMenu || !elements.bottomItems) {
            return;
        }
        if (!eventsBound) {
            bindDelegation();
            eventsBound = true;
        }
        try {
            var response = await FT.api('/api/menu/current');
            if (response.code !== 200 || !Array.isArray(response.data)) {
                throw new Error('菜单响应无效');
            }
            items = response.data.filter(function (menu) {
                return menu && ACTIONS[menu.menuKey] && menu.enabled !== false;
            }).sort(function (left, right) {
                return (left.orderNo || 0) - (right.orderNo || 0);
            });
            renderSurfaces();
        } catch (error) {
            items = [];
            widths = [];
            elements.headerMenu.replaceChildren();
            elements.moreDropdown.replaceChildren();
            elements.drawerMenu.replaceChildren();
            elements.bottomItems.replaceChildren();
            elements.moreWrap.hidden = true;
            console.error('加载后端菜单失败：', error);
        }
        if (document.fonts && document.fonts.ready) {
            document.fonts.ready.then(function () {
                widths = [];
                if (items.length > 0) {
                    measureWidths();
                    layoutDesktop();
                }
            });
        }
    }

    FT.menu = {
        init: init,
        refresh: function () {
            return init();
        }
    };
})();
