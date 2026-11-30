/**
 * 族谱前端 - 导出模块
 * 全量布局计算与 PDF 导出：宣纸背景 + 辈分水印 + 全量族谱 → 栅格化 → 单页 PDF。
 *
 * @author Family-Tree
 * @date 2026-08-09
 */
(function () {
    'use strict';

    const FT = window.FT;

    /** 栅格化后的最大像素数（1600 万），与长边 6000px 共同限制浏览器内存 */
    const MAX_EXPORT_PIXELS = 16000000;
    const MAX_EXPORT_EDGE = 6000;
    /** jsPDF 2.5.1 默认用户单位上限，防止页尺寸被静默截断后导致图片比例失真 */
    const MAX_PDF_PAGE_SIZE = 14400;
    const PNG_DATA_URL_PREFIX = 'data:image/png;base64,';

    // 计算全量布局（忽略折叠与「只看健在」「隐藏外嫁」过滤），返回布局节点、连线及树的宽高。
    // 临时清空 collapsedNodes / hideDeceased / hideMarryOut，结束后恢复，不影响当前视图。
    function layoutWholeTree() {
        const savedCollapsed = FT.state.collapsedNodes;
        const savedHideDeceased = FT.state.hideDeceased;
        const savedHideMarryOut = FT.state.hideMarryOut;
        FT.state.collapsedNodes = new Set();
        FT.state.hideDeceased = false;
        FT.state.hideMarryOut = false;
        FT.state.descendantMemo = new Map();
        try {
            const displayTree = FT.state.treeData || [];
            const layoutNodes = [];
            const links = [];
            let crossOffset = 0;
            displayTree.forEach(function (root) {
                crossOffset = FT.layoutSubTree(root, crossOffset, 0, layoutNodes, links).cross;
                crossOffset += FT.H_GAP * 2;
            });
            const totalCross = crossOffset;
            const horiz = FT.isHorizontal();
            let maxDepth = 0;
            layoutNodes.forEach(function (n) { if (n.depth > maxDepth) { maxDepth = n.depth; } });
            const mainExtent = horiz ? FT.NODE_WIDTH : FT.NODE_HEIGHT;
            const mainGap = horiz ? 60 : FT.V_GAP;
            const totalMain = maxDepth * (mainExtent + mainGap) + mainExtent;
            if (FT.state.layoutDirection === 'rl') {
                layoutNodes.forEach(function (n) { n.x = totalMain - n.x - FT.NODE_WIDTH; });
                links.forEach(function (link) { link.x1 = totalMain - link.x1; link.x2 = totalMain - link.x2; });
            }
            return {
                layoutNodes: layoutNodes,
                links: links,
                treeWidth: horiz ? totalMain : totalCross,
                treeHeight: horiz ? totalCross : totalMain,
                horiz: horiz
            };
        } finally {
            FT.state.collapsedNodes = savedCollapsed;
            FT.state.hideDeceased = savedHideDeceased;
            FT.state.hideMarryOut = savedHideMarryOut;
        }
    }

    // 导出用辈分水印：50 世按 10 列 × 5 行自右向左排布，每字下衬一团龙纹，
    // 登录人所属辈分以朱砂圈点高亮。全部使用内联属性（独立 SVG 无页面 CSS）。
    function drawExportWatermark(svgSel, width, height, dragonDataUrl) {
        const totalGenerations = 50;
        const perColumn = 5;
        const numCols = Math.ceil(totalGenerations / perColumn);
        // 登录人辈分以当前家族「我的节点」为准，避免多家族账号被全局字段串辈分
        const myGeneration = FT.getMyGeneration();
        const colW = width / numCols;
        const charSize = Math.max(36, Math.min(72, Math.round(height / perColumn * 0.35)));
        const dragonSize = charSize * 8 / 3;

        for (let g = 1; g <= totalGenerations; g++) {
            const colFromRight = Math.floor((g - 1) / perColumn);
            const rowInCol = (g - 1) % perColumn;
            const cx = width - (colFromRight + 0.5) * colW;
            const cy = height * (rowInCol + 0.5) / perColumn;
            const isHl = myGeneration === g;

            svgSel.append('image')
                .attr('href', dragonDataUrl)
                .attr('x', cx - dragonSize / 2)
                .attr('y', cy - dragonSize / 2)
                .attr('width', dragonSize)
                .attr('height', dragonSize)
                .attr('opacity', isHl ? 0.39 : 0.08)
                .attr('preserveAspectRatio', 'xMidYMid meet');

            if (isHl) {
                svgSel.append('circle')
                    .attr('cx', cx).attr('cy', cy)
                    .attr('r', charSize * 0.85)
                    .attr('fill', 'none')
                    .attr('stroke', '#a63a2b')
                    .attr('stroke-width', 2)
                    .attr('opacity', 0.65);
            }

            svgSel.append('text')
                .attr('x', cx).attr('y', cy)
                .attr('text-anchor', 'middle')
                .attr('dominant-baseline', 'central')
                .attr('font-family', FT.FONT_KAI)
                .attr('font-size', charSize)
                .attr('font-weight', isHl ? 700 : 400)
                .attr('fill', isHl ? '#a63a2b' : '#2b2622')
                .attr('opacity', isHl ? 0.65 : 0.13)
                .text(FT.state.generationNames[g] || '·');
        }
    }

    // 构建导出用独立 SVG：宣纸背景 + 辈分水印 + 全量族谱，返回 SVG 元素及画布宽高。
    function buildExportSvg(dragonDataUrl) {
        const layout = layoutWholeTree();
        const padX = 80;
        const padTop = 180;   // 预留血亲配偶弧线向上抬升的空间（最大约 170）
        const padBottom = 80;
        const width = layout.treeWidth + padX * 2;
        const height = layout.treeHeight + padTop + padBottom;
        // 创建 SVG 前拦截异常布局，避免把无效尺寸写入 DOM 或继续执行复杂绘制
        validateExportDimensions(width, height);

        const svgNS = 'http://www.w3.org/2000/svg';
        const svgEl = document.createElementNS(svgNS, 'svg');
        svgEl.setAttribute('xmlns', svgNS);
        svgEl.setAttribute('width', width);
        svgEl.setAttribute('height', height);
        svgEl.setAttribute('viewBox', '0 0 ' + width + ' ' + height);
        const svgSel = d3.select(svgEl);

        // 宣纸底色
        svgSel.append('rect').attr('width', width).attr('height', height).attr('fill', '#f0e8d2');

        // 辈分水印（垫于最底层）
        drawExportWatermark(svgSel, width, height, dragonDataUrl);

        // 全量族谱内容：临时把 gMain 指向导出组，复用 drawTreeContent
        const exportGroup = svgSel.append('g');
        const savedGMain = FT.state.gMain;
        FT.state.gMain = exportGroup;
        try {
            FT.drawTreeContent(layout.layoutNodes, layout.links, padX, padTop, layout.horiz, false);
        } finally {
            FT.state.gMain = savedGMain;
        }

        return { svgEl: svgEl, width: width, height: height };
    }

    function validateExportDimensions(width, height) {
        if (!Number.isFinite(width) || !Number.isFinite(height) || width <= 0 || height <= 0) {
            throw new Error('族谱画布尺寸无效');
        }
        if (width * height > MAX_EXPORT_PIXELS) {
            throw new Error('族谱尺寸超过1600万像素上限，请缩小族谱后重试');
        }
    }

    function fetchAsDataUrl(url) {
        return fetch(url).then(function (r) {
            if (!r.ok) {
                throw new Error('族谱背景图加载失败');
            }
            return r.blob();
        }).then(function (blob) {
            return new Promise(function (resolve, reject) {
                const reader = new FileReader();
                reader.onloadend = function () { resolve(reader.result); };
                reader.onerror = reject;
                reader.readAsDataURL(blob);
            });
        });
    }

    function releaseImage(img) {
        if (!img) {
            return;
        }
        img.onload = null;
        img.onerror = null;
        img.removeAttribute('src');
    }

    function loadImage(src) {
        return new Promise(function (resolve, reject) {
            const img = new Image();
            img.onload = function () { resolve(img); };
            img.onerror = function () {
                releaseImage(img);
                reject(new Error('族谱图片加载失败'));
            };
            img.src = src;
        });
    }

    /**
     * 创建导出进度全屏蒙层，返回蒙层元素及更新消息的方法。
     *
     * @returns {{overlay: HTMLElement, setMessage: function(string): void, remove: function(): void}}
     */
    function createProgressOverlay() {
        var overlay = document.createElement('div');
        overlay.id = 'export-progress-overlay';
        overlay.style.cssText = 'position:fixed;top:0;left:0;width:100%;height:100%;'
            + 'background:rgba(0,0,0,0.55);z-index:99999;'
            + 'display:flex;align-items:center;justify-content:center;';

        var box = document.createElement('div');
        box.style.cssText = 'background:#f0e8d2;border-radius:8px;padding:32px 48px;'
            + 'text-align:center;box-shadow:0 4px 24px rgba(0,0,0,0.3);';

        var msg = document.createElement('div');
        msg.id = 'export-progress-msg';
        msg.style.cssText = 'font-family:"KaiTi","楷体",serif;font-size:18px;color:#2b2622;'
            + 'margin-bottom:12px;';
        msg.textContent = '正在生成族谱…';

        var dots = document.createElement('div');
        dots.style.cssText = 'display:flex;justify-content:center;gap:6px;';
        for (var i = 0; i < 3; i++) {
            var dot = document.createElement('span');
            dot.style.cssText = 'width:8px;height:8px;border-radius:50%;background:#a63a2b;'
                + 'animation:exportPulse 1.2s infinite ease-in-out;';
            dot.style.animationDelay = (i * 0.2) + 's';
            dots.appendChild(dot);
        }

        box.appendChild(msg);
        box.appendChild(dots);
        overlay.appendChild(box);

        // 注入脉冲动画样式（仅注入一次）
        if (!document.getElementById('export-progress-style')) {
            var style = document.createElement('style');
            style.id = 'export-progress-style';
            style.textContent = '@keyframes exportPulse{'
                + '0%,80%,100%{transform:scale(0.4);opacity:0.3;}'
                + '40%{transform:scale(1);opacity:1;}'
                + '}';
            document.head.appendChild(style);
        }

        document.body.appendChild(overlay);

        return {
            overlay: overlay,
            setMessage: function (text) {
                msg.textContent = text;
            },
            remove: function () {
                if (overlay.parentNode) {
                    overlay.parentNode.removeChild(overlay);
                }
            }
        };
    }

    // 导出族谱 PDF：全量渲染 → 栅格化 → 单页自定义尺寸 PDF 下载。
    // 导出过程中显示全屏进度蒙层，各阶段更新提示文字。
    async function exportToPdf() {
        var btn = document.getElementById('btn-export');
        if (!btn) {
            FT.toast('导出按钮不可用', 'error');
            return;
        }
        if (!FT.state.treeData || FT.state.treeData.length === 0) {
            FT.toast('当前家族暂无族谱数据，无法导出', 'warning');
            return;
        }
        if (!window.jspdf || typeof window.jspdf.jsPDF !== 'function') {
            FT.toast('PDF 组件未加载，请刷新页面后重试', 'error');
            return;
        }

        var originalText = btn.textContent;
        btn.disabled = true;
        btn.textContent = '导出中…';

        var progress = createProgressOverlay();

        try {
            // 龙纹内联为 base64（SVG 作为图片加载时不允许外部资源）
            var dragonDataUrl = await fetchAsDataUrl('/img/longwen.png');

            // 阶段一：渲染族谱 SVG
            progress.setMessage('正在渲染族谱…');
            var built = buildExportSvg(dragonDataUrl);

            var scale = Math.min(2, MAX_EXPORT_EDGE / Math.max(built.width, built.height),
                Math.sqrt(MAX_EXPORT_PIXELS / (built.width * built.height)));
            var canvasWidth = Math.round(built.width * scale);
            var canvasHeight = Math.round(built.height * scale);
            validateExportDimensions(canvasWidth, canvasHeight);
            if (canvasWidth > MAX_EXPORT_EDGE || canvasHeight > MAX_EXPORT_EDGE) {
                throw new Error('族谱导出尺寸超过浏览器上限');
            }

            var svgStr = new XMLSerializer().serializeToString(built.svgEl);
            var svgUrl = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svgStr);
            var img;
            var canvas;
            try {
                img = await loadImage(svgUrl);
                if (!Number.isFinite(img.naturalWidth) || !Number.isFinite(img.naturalHeight)
                        || img.naturalWidth <= 0 || img.naturalHeight <= 0) {
                    throw new Error('族谱图片尺寸无效');
                }

                // 阶段二：栅格化为位图
                progress.setMessage('正在生成图片…');
                canvas = document.createElement('canvas');
                canvas.width = canvasWidth;
                canvas.height = canvasHeight;
                var ctx = canvas.getContext('2d');
                if (!ctx) {
                    throw new Error('浏览器无法创建画布');
                }
                ctx.fillStyle = '#f0e8d2';
                ctx.fillRect(0, 0, canvas.width, canvas.height);
                ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
                var pngUrl = canvas.toDataURL('image/png');
                if (typeof pngUrl !== 'string' || pngUrl.indexOf(PNG_DATA_URL_PREFIX) !== 0
                        || pngUrl.length === PNG_DATA_URL_PREFIX.length) {
                    throw new Error('族谱图片生成失败');
                }
            } finally {
                // 成功或异常均释放中间对象，避免大族谱导出时内存占用过高
                releaseImage(img);
                if (canvas) {
                    canvas.width = 0;
                    canvas.height = 0;
                }
            }

            // 阶段三：生成 PDF
            progress.setMessage('正在生成 PDF…');
            // 单页 PDF，页面尺寸按族谱实际比例（px → pt），并遵守 jsPDF 的页面上限
            var pdfScale = Math.min(0.75, MAX_PDF_PAGE_SIZE / built.width, MAX_PDF_PAGE_SIZE / built.height);
            var wPt = built.width * pdfScale;
            var hPt = built.height * pdfScale;
            if (!Number.isFinite(wPt) || !Number.isFinite(hPt) || wPt <= 0 || hPt <= 0
                    || wPt > MAX_PDF_PAGE_SIZE || hPt > MAX_PDF_PAGE_SIZE) {
                throw new Error('PDF 页面尺寸无效');
            }
            var pdf = new window.jspdf.jsPDF({
                orientation: wPt >= hPt ? 'landscape' : 'portrait',
                unit: 'pt',
                format: [wPt, hPt],
                compress: true
            });
            pdf.addImage(pngUrl, 'PNG', 0, 0, wPt, hPt);
            var d = new Date();
            var stamp = d.getFullYear() + ('0' + (d.getMonth() + 1)).slice(-2) + ('0' + d.getDate()).slice(-2);
            pdf.save('族谱_' + stamp + '.pdf');
        } catch (e) {
            FT.toast('导出失败：' + (e && e.message ? e.message : e));
        } finally {
            progress.remove();
            btn.disabled = false;
            btn.textContent = originalText;
        }
    }

    FT.exportToPdf = exportToPdf;
})();
