document.addEventListener("DOMContentLoaded", () => {
    initTooltips();
    initAutoDismissAlerts();
    initProductDetailModal();
    initStockAdjustModal();
    initDeleteModal();
    initProductForm();
});

function initTooltips() {
    if (typeof bootstrap === "undefined") return;
    document.querySelectorAll('[data-bs-toggle="tooltip"]').forEach((el) => {
        new bootstrap.Tooltip(el);
    });
}

function initAutoDismissAlerts() {
    document.querySelectorAll(".wms-auto-dismiss").forEach((alertEl) => {
        setTimeout(() => {
            if (typeof bootstrap !== "undefined") {
                const instance = bootstrap.Alert.getOrCreateInstance(alertEl);
                instance.close();
            } else {
                alertEl.remove();
            }
        }, 6000);
    });
}

function formatNumber(value) {
    const num = Number(value);
    if (!Number.isFinite(num)) return "0";
    const isInt = Math.abs(num - Math.round(num)) < 1e-9;
    return num.toLocaleString("en-US", {
        minimumFractionDigits: isInt ? 0 : 2,
        maximumFractionDigits: isInt ? 0 : 2,
    });
}

function initProductDetailModal() {
    const modalEl = document.getElementById("productDetailModal");
    if (!modalEl) return;

    modalEl.addEventListener("show.bs.modal", (event) => {
        const btn = event.relatedTarget;
        if (!btn) return;

        const d = btn.dataset;
        setText("detailCode", d.code || "—");
        setText("detailName", d.name || "—");
        setText("detailCategory", d.category || "Chưa phân loại");
        setText("detailBrand", d.brand || "—");
        setText("detailPrice", formatNumber(d.price) + " đ");
        setText("detailTotalValue", formatNumber(Number(d.price || 0) * Number(d.quantity || 0)) + " đ");
        setText("detailQuantity", (d.quantity || "0") + (d.unit ? " " + d.unit : ""));
        setText("detailDescription", d.description || "Không có mô tả chi tiết.");
        setText("detailCreatedAt", d.createdAt || "—");
        setText("detailUpdatedAt", d.updatedAt || "—");

        const editLink = document.getElementById("detailEditLink");
        if (editLink && d.editUrl) {
            editLink.href = d.editUrl;
        }

        const statusBadge = document.getElementById("detailStatusBadge");
        if (statusBadge) {
            const qty = Number(d.quantity || 0);
            statusBadge.className = "wms-status-pill";
            if (qty === 0) {
                statusBadge.classList.add("status-out");
                statusBadge.innerHTML = '<span class="wms-status-dot"></span>Hết hàng';
            } else if (qty <= 10) {
                statusBadge.classList.add("status-low");
                statusBadge.innerHTML = '<span class="wms-status-dot"></span>Sắp hết hàng';
            } else {
                statusBadge.classList.add("status-in");
                statusBadge.innerHTML = '<span class="wms-status-dot"></span>Còn hàng';
            }
        }

        // Copy safely rendered Thymeleaf attributes list from the row
        const attrsContainer = document.getElementById("detailAttributesBody");
        const row = btn.closest("tr");
        const hiddenAttrs = row ? row.querySelector(".product-attrs-template") : null;
        if (attrsContainer) {
            if (hiddenAttrs && hiddenAttrs.children.length > 0) {
                attrsContainer.innerHTML = hiddenAttrs.innerHTML;
            } else {
                attrsContainer.innerHTML = '<div class="text-muted small">Chưa có thuộc tính mở rộng.</div>';
            }
        }
    });
}

function initStockAdjustModal() {
    const modalEl = document.getElementById("stockAdjustModal");
    if (!modalEl) return;

    const form = document.getElementById("stockAdjustForm");
    const amountInput = document.getElementById("stockAmountInput");
    const submitBtn = document.getElementById("stockAdjustSubmitBtn");
    const previewBox = document.getElementById("stockPreviewBox");
    const modeInputs = modalEl.querySelectorAll('input[name="actionType"]');

    let currentQty = 0;
    let currentUnit = "";

    function updatePreview() {
        const selectedMode = modalEl.querySelector('input[name="actionType"]:checked')?.value || "in";
        const amount = parseInt(amountInput.value, 10);

        if (Number.isNaN(amount) || amount < 0 || (selectedMode !== "set" && amount === 0)) {
            previewBox.className = "alert alert-light border small mb-0";
            previewBox.innerHTML = `Tồn kho hiện tại: <strong>${currentQty} ${escapeHtml(currentUnit)}</strong>. Hãy nhập số lượng hợp lệ.`;
            submitBtn.disabled = true;
            return;
        }

        let nextQty = currentQty;
        if (selectedMode === "in") nextQty = currentQty + amount;
        else if (selectedMode === "out") nextQty = currentQty - amount;
        else if (selectedMode === "set") nextQty = amount;

        if (nextQty < 0) {
            previewBox.className = "alert alert-danger small mb-0";
            previewBox.innerHTML = `<i class="bi bi-exclamation-triangle-fill me-1"></i>Số lượng xuất (${amount}) vượt quá tồn kho hiện tại (${currentQty}).`;
            submitBtn.disabled = true;
        } else {
            const diff = nextQty - currentQty;
            const diffStr = diff > 0 ? `+${diff}` : `${diff}`;
            previewBox.className = "alert alert-primary small mb-0";
            previewBox.innerHTML = `Tồn kho sau cập nhật: <strong>${currentQty} → ${nextQty} ${escapeHtml(currentUnit)}</strong> <span class="ms-1 opacity-75">(${diffStr})</span>`;
            submitBtn.disabled = false;
        }
    }

    modalEl.addEventListener("show.bs.modal", (event) => {
        const btn = event.relatedTarget;
        if (!btn) return;

        const d = btn.dataset;
        currentQty = parseInt(d.quantity || "0", 10);
        currentUnit = d.unit || "";

        if (form && d.stockUrl) {
            form.action = d.stockUrl;
        }
        setText("stockProductName", d.name || "—");
        setText("stockProductCode", d.code || "—");
        setText("stockCurrentQty", `${currentQty}${currentUnit ? " " + currentUnit : ""}`);

        const inRadio = document.getElementById("stockModeIn");
        if (inRadio) inRadio.checked = true;
        amountInput.value = "1";
        updatePreview();
    });

    amountInput.addEventListener("input", updatePreview);
    modeInputs.forEach((radio) => {
        radio.addEventListener("change", () => {
            if (radio.value === "set") {
                amountInput.min = "0";
                amountInput.value = String(currentQty);
            } else {
                amountInput.min = "1";
                if (amountInput.value === "0" || amountInput.value === "") {
                    amountInput.value = "1";
                }
            }
            updatePreview();
        });
    });
}

function initDeleteModal() {
    const modalEl = document.getElementById("deleteConfirmModal");
    if (!modalEl) return;

    const form = document.getElementById("deleteConfirmForm");
    modalEl.addEventListener("show.bs.modal", (event) => {
        const btn = event.relatedTarget;
        if (!btn) return;
        const d = btn.dataset;
        if (form && d.deleteUrl) {
            form.action = d.deleteUrl;
        }
        setText("deleteProductName", d.name || "—");
        setText("deleteProductCode", d.code || "—");
    });
}

function initProductForm() {
    const form = document.getElementById("productForm");
    if (!form) return;

    const attrList = document.getElementById("attributesList");
    const addAttrBtn = document.getElementById("addAttributeBtn");
    const emptyHint = document.getElementById("emptyAttrHint");

    function refreshEmptyHint() {
        if (!emptyHint || !attrList) return;
        const hasRows = attrList.querySelectorAll(".wms-attr-row").length > 0;
        emptyHint.classList.toggle("d-none", hasRows);
    }

    function createAttrRow(key = "", val = "") {
        const row = document.createElement("div");
        row.className = "row g-2 align-items-center mb-2 wms-attr-row";
        row.innerHTML = `
            <div class="col-5">
                <input type="text" name="attrKeys" class="form-control" placeholder="Tên thuộc tính (VD: Màu sắc)" value="${escapeAttr(key)}">
            </div>
            <div class="col-6">
                <input type="text" name="attrValues" class="form-control" placeholder="Giá trị (VD: Đen nhám)" value="${escapeAttr(val)}">
            </div>
            <div class="col-1 text-end">
                <button type="button" class="wms-icon-btn btn-del remove-attr-btn" title="Xóa dòng">
                    <i class="bi bi-x-lg"></i>
                </button>
            </div>
        `;
        row.querySelector(".remove-attr-btn").addEventListener("click", () => {
            row.remove();
            refreshEmptyHint();
        });
        return row;
    }

    if (attrList) {
        attrList.querySelectorAll(".remove-attr-btn").forEach((btn) => {
            btn.addEventListener("click", () => {
                btn.closest(".wms-attr-row")?.remove();
                refreshEmptyHint();
            });
        });
    }

    if (addAttrBtn && attrList) {
        addAttrBtn.addEventListener("click", () => {
            const row = createAttrRow();
            attrList.appendChild(row);
            refreshEmptyHint();
            row.querySelector('input[name="attrKeys"]')?.focus();
        });
    }

    document.querySelectorAll(".wms-attr-chip").forEach((chip) => {
        chip.addEventListener("click", () => {
            if (!attrList) return;
            const key = chip.dataset.attrKey || "";
            const row = createAttrRow(key, "");
            attrList.appendChild(row);
            refreshEmptyHint();
            row.querySelector('input[name="attrValues"]')?.focus();
        });
    });

    refreshEmptyHint();

    // Live Preview card
    const codeIn = document.getElementById("productCode");
    const nameIn = document.getElementById("name");
    const catIn = document.getElementById("category");
    const brandIn = document.getElementById("brand");
    const priceIn = document.getElementById("price");
    const qtyIn = document.getElementById("quantity");
    const unitIn = document.getElementById("unit");

    function updateFormPreview() {
        const code = (codeIn?.value || "").trim() || "CHƯA CÓ MÃ";
        const name = (nameIn?.value || "").trim() || "Tên sản phẩm mới";
        const cat = (catIn?.value || "").trim() || "Chưa phân loại";
        const brand = (brandIn?.value || "").trim() || "—";
        const price = Math.max(0, parseFloat(priceIn?.value || "0") || 0);
        const qty = Math.max(0, parseInt(qtyIn?.value || "0", 10) || 0);
        const unit = (unitIn?.value || "").trim();

        setText("previewCode", code);
        setText("previewName", name);
        setText("previewCategory", cat);
        setText("previewBrand", brand);
        setText("previewPrice", formatNumber(price) + " đ");
        setText("previewQty", qty + (unit ? " " + unit : ""));
        setText("previewTotal", formatNumber(price * qty) + " đ");

        const badge = document.getElementById("previewStatus");
        if (badge) {
            badge.className = "wms-status-pill";
            if (qty === 0) {
                badge.classList.add("status-out");
                badge.innerHTML = '<span class="wms-status-dot"></span>Hết hàng';
            } else if (qty <= 10) {
                badge.classList.add("status-low");
                badge.innerHTML = '<span class="wms-status-dot"></span>Sắp hết hàng';
            } else {
                badge.classList.add("status-in");
                badge.innerHTML = '<span class="wms-status-dot"></span>Còn hàng';
            }
        }
    }

    [codeIn, nameIn, catIn, brandIn, priceIn, qtyIn, unitIn].forEach((input) => {
        if (input) input.addEventListener("input", updateFormPreview);
    });
    updateFormPreview();
}

function setText(id, text) {
    const el = document.getElementById(id);
    if (el) el.textContent = text;
}

function escapeHtml(str) {
    return String(str)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;");
}

function escapeAttr(str) {
    return escapeHtml(str).replace(/'/g, "&#39;");
}
