/**
 * PDF 导出边界隔离测试：使用 Node 内置测试器模拟浏览器与 jsPDF，不访问网络。
 *
 * @author Family-Tree
 * @date 2026-11-30
 */
'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const exportSource = fs.readFileSync(
    path.resolve(__dirname, '../../../main/resources/static/js/ft/export.js'), 'utf8');

class MockElement {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.attributes = {};
        this.style = {};
        this.parentNode = null;
        this.textContent = '';
        this.disabled = false;
    }

    setAttribute(name, value) {
        this.attributes[name] = String(value);
    }

    appendChild(child) {
        child.parentNode = this;
        this.children.push(child);
        return child;
    }

    removeChild(child) {
        const index = this.children.indexOf(child);
        if (index >= 0) {
            this.children.splice(index, 1);
            child.parentNode = null;
        }
        return child;
    }
}

function createSelection(element) {
    return {
        append: function (tagName) {
            return createSelection(element.appendChild(new MockElement(tagName)));
        },
        attr: function (name, value) {
            element.setAttribute(name, value);
            return this;
        },
        text: function (value) {
            element.textContent = value;
            return this;
        }
    };
}

function createHarness(options = {}) {
    const toasts = [];
    const canvases = [];
    const svgElements = [];
    const pdfOptions = [];
    const addedImages = [];
    const savedFiles = [];
    const images = [];
    const button = new MockElement('button');
    button.textContent = '导出 PDF';

    const context = {
        fillRect: function () {},
        drawImage: function () {
            if (options.drawImageError) {
                throw options.drawImageError;
            }
        }
    };

    class MockCanvas extends MockElement {
        constructor() {
            super('canvas');
            this.width = 300;
            this.height = 150;
            canvases.push(this);
        }

        getContext() {
            if (options.contextError) {
                throw options.contextError;
            }
            return options.nullContext ? null : context;
        }

        toDataURL() {
            if (options.toDataUrlError) {
                throw options.toDataUrlError;
            }
            return options.pngUrl === undefined ? 'data:image/png;base64,aW1hZ2U=' : options.pngUrl;
        }
    }

    class MockImage {
        constructor() {
            this.naturalWidth = options.naturalWidth === undefined ? 296 : options.naturalWidth;
            this.naturalHeight = options.naturalHeight === undefined ? 392 : options.naturalHeight;
            this.src = '';
            images.push(this);
        }

        set src(value) {
            this.currentSrc = value;
            if (!value) {
                return;
            }
            queueMicrotask(() => {
                if (options.imageError) {
                    this.onerror();
                } else {
                    this.onload();
                }
            });
        }

        get src() {
            return this.currentSrc;
        }

        removeAttribute(name) {
            if (name === 'src') {
                this.currentSrc = '';
            }
        }
    }

    class MockFileReader {
        readAsDataURL() {
            this.result = 'data:image/png;base64,ZHJhZ29u';
            queueMicrotask(() => this.onloadend());
        }
    }

    class MockXmlSerializer {
        serializeToString() {
            return '<svg xmlns="http://www.w3.org/2000/svg"></svg>';
        }
    }

    class MockJsPdf {
        constructor(config) {
            pdfOptions.push(config);
        }

        addImage() {
            if (options.addImageError) {
                throw options.addImageError;
            }
            addedImages.push(Array.from(arguments));
        }

        save(fileName) {
            savedFiles.push(fileName);
        }
    }

    const document = {
        body: new MockElement('body'),
        head: new MockElement('head'),
        getElementById: function (id) {
            if (id === 'btn-export') {
                return button;
            }
            if (id === 'export-progress-style') {
                return new MockElement('style');
            }
            return null;
        },
        createElement: function (tagName) {
            return tagName === 'canvas' ? new MockCanvas() : new MockElement(tagName);
        },
        createElementNS: function (namespace, tagName) {
            const element = new MockElement(tagName);
            svgElements.push(element);
            return element;
        }
    };

    const ft = {
        state: {
            treeData: options.treeData === undefined ? [{id: 1}] : options.treeData,
            collapsedNodes: new Set(),
            hideDeceased: false,
            hideMarryOut: false,
            descendantMemo: new Map(),
            generationNames: {},
            layoutDirection: 'tb',
            gMain: null
        },
        NODE_WIDTH: 64,
        NODE_HEIGHT: 132,
        H_GAP: 36,
        V_GAP: 48,
        FONT_KAI: 'serif',
        isHorizontal: function () {
            return Boolean(options.horizontal);
        },
        layoutSubTree: function (node, crossStart, depth, layoutNodes) {
            layoutNodes.push({x: 0, y: 0, depth: depth});
            return {cross: options.treeCross === undefined ? 64 : options.treeCross};
        },
        drawTreeContent: function () {},
        getMyGeneration: function () {
            return null;
        },
        toast: function (message, level) {
            toasts.push({message: message, level: level});
        }
    };

    const window = {
        FT: ft,
        jspdf: options.missingJsPdf ? undefined : {jsPDF: MockJsPdf}
    };

    vm.runInNewContext(exportSource, {
        window: window,
        document: document,
        d3: {select: createSelection},
        fetch: async function () {
            return {
                ok: options.fetchOk !== false,
                blob: async function () {
                    return {};
                }
            };
        },
        FileReader: MockFileReader,
        Image: MockImage,
        XMLSerializer: MockXmlSerializer
    }, {filename: 'export.js'});

    return {
        exportToPdf: function () {
            return window.FT.exportToPdf();
        },
        button: button,
        toasts: toasts,
        canvases: canvases,
        svgElements: svgElements,
        pdfOptions: pdfOptions,
        addedImages: addedImages,
        savedFiles: savedFiles,
        images: images
    };
}

test('rejects non-finite and zero layout dimensions before creating SVG', async function () {
    for (const treeCross of [NaN, Infinity, -232]) {
        const harness = createHarness({treeCross: treeCross});
        await harness.exportToPdf();

        assert.match(harness.toasts[0].message, /族谱画布尺寸无效/);
        assert.equal(harness.svgElements.length, 0);
        assert.equal(harness.canvases.length, 0);
        assert.equal(harness.pdfOptions.length, 0);
    }
});

test('rejects oversized layout before creating SVG', async function () {
    const harness = createHarness({treeCross: 50000});
    await harness.exportToPdf();

    assert.match(harness.toasts[0].message, /1600万像素上限/);
    assert.equal(harness.svgElements.length, 0);
    assert.equal(harness.canvases.length, 0);
});

test('stops when the background image request fails', async function () {
    const harness = createHarness({fetchOk: false});
    await harness.exportToPdf();

    assert.match(harness.toasts[0].message, /族谱背景图加载失败/);
    assert.equal(harness.svgElements.length, 0);
});

test('reports SVG image load failure without creating a canvas', async function () {
    const harness = createHarness({imageError: true});
    await harness.exportToPdf();

    assert.match(harness.toasts[0].message, /族谱图片加载失败/);
    assert.equal(harness.canvases.length, 0);
    assert.equal(harness.images[0].src, '');
});

test('rejects an image with invalid natural dimensions', async function () {
    const harness = createHarness({naturalWidth: 0});
    await harness.exportToPdf();

    assert.match(harness.toasts[0].message, /族谱图片尺寸无效/);
    assert.equal(harness.canvases.length, 0);
    assert.equal(harness.images[0].src, '');
});

test('reports unavailable canvas context and resets the canvas', async function () {
    const harness = createHarness({nullContext: true});
    await harness.exportToPdf();

    assert.match(harness.toasts[0].message, /浏览器无法创建画布/);
    assert.equal(harness.canvases[0].width, 0);
    assert.equal(harness.canvases[0].height, 0);
    assert.equal(harness.pdfOptions.length, 0);
});

test('rejects empty PNG data URLs before calling jsPDF', async function () {
    for (const pngUrl of ['', 'data:,', 'data:image/png;base64,']) {
        const harness = createHarness({pngUrl: pngUrl});
        await harness.exportToPdf();

        assert.match(harness.toasts[0].message, /族谱图片生成失败/);
        assert.equal(harness.canvases[0].width, 0);
        assert.equal(harness.canvases[0].height, 0);
        assert.equal(harness.pdfOptions.length, 0);
    }
});

test('releases image and canvas when rasterization throws', async function () {
    for (const options of [
        {drawImageError: new Error('canvas allocation failed')},
        {toDataUrlError: new Error('encoding failed')}
    ]) {
        const harness = createHarness(options);
        await harness.exportToPdf();

        assert.match(harness.toasts[0].message, /导出失败/);
        assert.equal(harness.images[0].src, '');
        assert.equal(harness.canvases[0].width, 0);
        assert.equal(harness.canvases[0].height, 0);
        assert.equal(harness.pdfOptions.length, 0);
    }
});

test('caps custom PDF page dimensions at the jsPDF limit', async function () {
    const harness = createHarness({treeCross: 39928});
    await harness.exportToPdf();

    assert.equal(harness.toasts.length, 0);
    assert.equal(harness.pdfOptions.length, 1);
    const format = harness.pdfOptions[0].format;
    assert.equal(format[0], 14400);
    assert.ok(Number.isFinite(format[1]) && format[1] > 0 && format[1] <= 14400);
    assert.equal(harness.pdfOptions[0].orientation, 'landscape');
    assert.deepEqual(harness.addedImages[0].slice(2), [0, 0, format[0], format[1]]);
    assert.ok(harness.canvases[0].width <= 6000 && harness.canvases[0].height <= 6000);
    assert.equal(harness.savedFiles.length, 1);
});

test('exports a normal tree and restores button state', async function () {
    const harness = createHarness();
    await harness.exportToPdf();

    assert.equal(harness.toasts.length, 0);
    assert.deepEqual(Array.from(harness.pdfOptions[0].format), [222, 294]);
    assert.equal(harness.pdfOptions[0].orientation, 'portrait');
    assert.equal(harness.savedFiles.length, 1);
    assert.match(harness.savedFiles[0], /^族谱_\d{8}\.pdf$/);
    assert.equal(harness.button.disabled, false);
    assert.equal(harness.button.textContent, '导出 PDF');
});
