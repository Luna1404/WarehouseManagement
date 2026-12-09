package com.warehouse.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.warehouse.model.Product;
import com.warehouse.service.ProductService;

@Controller
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    // Main warehouse dashboard & product list with combined filters
    @GetMapping
    public String getAllProducts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "newest") String sort,
            Model model) {

        populateDashboardModel(model, keyword, category, status, sort);
        return "products";
    }

    // Search products (backward compatible route)
    @GetMapping("/search")
    public String searchProducts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "newest") String sort,
            Model model) {

        populateDashboardModel(model, keyword, category, status, sort);
        return "products";
    }

    // Filter by category (backward compatible route)
    @GetMapping("/category")
    public String filterByCategory(
            @RequestParam String category,
            Model model) {

        populateDashboardModel(model, null, category, null, "newest");
        return "products";
    }

    // Low stock products (quantity <= 10, backward compatible route)
    @GetMapping("/low-stock")
    public String getLowStockProducts(Model model) {
        populateDashboardModel(model, null, null, "alert", "qty_asc");
        return "products";
    }

    // Show add form
    @GetMapping("/add")
    public String showAddForm(Model model) {
        model.addAttribute("product", new Product());
        model.addAttribute("isEdit", false);
        model.addAttribute("pageTitle", "Thêm sản phẩm mới");
        model.addAttribute("categories", productService.getAllCategories());
        return "product-form";
    }

    // Add product
    @PostMapping("/add")
    public String addProduct(
            @ModelAttribute Product product,
            @RequestParam(name = "attrKeys", required = false) List<String> attrKeys,
            @RequestParam(name = "attrValues", required = false) List<String> attrValues,
            Model model,
            RedirectAttributes redirectAttributes) {

        product.setAttributes(productService.buildAttributesMap(attrKeys, attrValues));

        try {
            Product saved = productService.addProduct(product);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã thêm sản phẩm \"" + saved.getName() + "\" (" + saved.getProductCode() + ") vào kho."
            );
            return "redirect:/products";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("product", product);
            model.addAttribute("isEdit", false);
            model.addAttribute("pageTitle", "Thêm sản phẩm mới");
            model.addAttribute("categories", productService.getAllCategories());
            model.addAttribute("errorMessage", ex.getMessage());
            return "product-form";
        }
    }

    // Show edit form
    @GetMapping("/edit/{id}")
    public String showEditForm(
            @PathVariable String id,
            Model model,
            RedirectAttributes redirectAttributes) {

        try {
            model.addAttribute("product", productService.getProductById(id));
            model.addAttribute("isEdit", true);
            model.addAttribute("pageTitle", "Cập nhật sản phẩm");
            model.addAttribute("categories", productService.getAllCategories());
            return "product-form";
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/products";
        }
    }

    // Update product
    @PostMapping("/edit/{id}")
    public String updateProduct(
            @PathVariable String id,
            @ModelAttribute Product product,
            @RequestParam(name = "attrKeys", required = false) List<String> attrKeys,
            @RequestParam(name = "attrValues", required = false) List<String> attrValues,
            Model model,
            RedirectAttributes redirectAttributes) {

        product.setId(id);
        product.setAttributes(productService.buildAttributesMap(attrKeys, attrValues));

        try {
            Product updated = productService.updateProduct(id, product);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã cập nhật sản phẩm \"" + updated.getName() + "\" (" + updated.getProductCode() + ")."
            );
            return "redirect:/products";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("product", product);
            model.addAttribute("isEdit", true);
            model.addAttribute("pageTitle", "Cập nhật sản phẩm");
            model.addAttribute("categories", productService.getAllCategories());
            model.addAttribute("errorMessage", ex.getMessage());
            return "product-form";
        }
    }

    // Quick stock adjustment (Import / Export / Stocktake)
    @PostMapping("/stock/{id}")
    public String adjustStock(
            @PathVariable String id,
            @RequestParam String actionType,
            @RequestParam int amount,
            RedirectAttributes redirectAttributes) {

        try {
            Product updated = productService.adjustStock(id, actionType, amount);
            String actionLabel = switch (actionType.trim().toLowerCase()) {
                case "in" -> "Nhập thêm " + amount;
                case "out" -> "Xuất kho " + amount;
                case "set" -> "Cập nhật kiểm kê thành " + amount;
                default -> "Cập nhật tồn kho";
            };
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    actionLabel + " cho \"" + updated.getName() + "\". Tồn kho hiện tại: " + updated.getQuantity() + "."
            );
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/products";
    }

    // Delete product
    @PostMapping("/delete/{id}")
    public String deleteProduct(
            @PathVariable String id,
            RedirectAttributes redirectAttributes) {

        try {
            Product existing = productService.getProductById(id);
            productService.deleteProduct(id);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Đã xóa sản phẩm \"" + existing.getName() + "\" (" + existing.getProductCode() + ")."
            );
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }

        return "redirect:/products";
    }

    // Export filtered products as CSV
    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "newest") String sort) {

        List<Product> filtered = productService.filterProducts(keyword, category, status, sort);
        String csv = productService.exportToCsv(filtered);
        byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);

        String filename = "warehouse-products-" + LocalDate.now() + ".csv";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());

        return ResponseEntity.ok()
                .headers(headers)
                .body(bytes);
    }

    private void populateDashboardModel(
            Model model,
            String keyword,
            String category,
            String status,
            String sort) {

        List<Product> filteredProducts = productService.filterProducts(keyword, category, status, sort);
        ProductService.DashboardStats stats = productService.getDashboardStats();

        boolean hasActiveFilters = (keyword != null && !keyword.isBlank())
                || (category != null && !category.isBlank())
                || (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status))
                || (sort != null && !sort.isBlank() && !"newest".equalsIgnoreCase(sort));

        model.addAttribute("products", filteredProducts);
        model.addAttribute("stats", stats);
        model.addAttribute("categories", productService.getAllCategories());
        model.addAttribute("keyword", keyword != null ? keyword : "");
        model.addAttribute("selectedCategory", category != null ? category : "");
        model.addAttribute("selectedStatus", status != null ? status : "");
        model.addAttribute("selectedSort", sort != null ? sort : "newest");
        model.addAttribute("hasActiveFilters", hasActiveFilters);
    }
}
