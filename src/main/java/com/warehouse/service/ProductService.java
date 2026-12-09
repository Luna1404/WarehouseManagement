package com.warehouse.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.warehouse.model.Product;
import com.warehouse.repository.ProductRepository;

@Service
public class ProductService {

    public static final int LOW_STOCK_THRESHOLD = 10;
    private static final DateTimeFormatter CSV_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public record DashboardStats(
            long totalProducts,
            long totalQuantity,
            double totalInventoryValue,
            long inStockCount,
            long lowStockCount,
            long outOfStockCount,
            long alertStockCount,
            long categoryCount,
            Map<String, Long> categoryCounts
    ) {
    }

    // Get all products
    public List<Product> getAllProducts() {
        return productRepository.findAll();
    }

    // Get product by ID
    public Product getProductById(String id) {
        return productRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Không tìm thấy sản phẩm với ID: " + id));
    }

    // Combined filter + sort
    public List<Product> filterProducts(
            String keyword,
            String category,
            String status,
            String sortBy) {

        String normalizedKeyword = normalize(keyword);
        String normalizedCategory = normalize(category);
        String normalizedStatus = normalize(status);
        String normalizedSort = normalize(sortBy);

        return productRepository.findAll().stream()
                .filter(p -> matchesKeyword(p, normalizedKeyword))
                .filter(p -> matchesCategory(p, normalizedCategory))
                .filter(p -> matchesStatus(p, normalizedStatus))
                .sorted(buildComparator(normalizedSort))
                .toList();
    }

    // Dashboard statistics across entire warehouse
    public DashboardStats getDashboardStats() {
        List<Product> all = productRepository.findAll();

        long totalProducts = all.size();
        long totalQuantity = 0;
        double totalValue = 0;
        long inStock = 0;
        long lowStock = 0;
        long outOfStock = 0;

        Map<String, Long> categoryCounts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (Product p : all) {
            int qty = Math.max(0, p.getQuantity());
            double price = Math.max(0, p.getPrice());
            totalQuantity += qty;
            totalValue += price * qty;

            if (qty == 0) {
                outOfStock++;
            } else if (qty <= LOW_STOCK_THRESHOLD) {
                lowStock++;
            } else {
                inStock++;
            }

            String cat = p.getCategory();
            if (cat != null && !cat.isBlank()) {
                categoryCounts.merge(cat.trim(), 1L, Long::sum);
            }
        }

        return new DashboardStats(
                totalProducts,
                totalQuantity,
                totalValue,
                inStock,
                lowStock,
                outOfStock,
                lowStock + outOfStock,
                categoryCounts.size(),
                categoryCounts
        );
    }

    // Distinct categories sorted A-Z
    public List<String> getAllCategories() {
        return productRepository.findAll().stream()
                .map(Product::getCategory)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    // Add product
    public Product addProduct(Product product) {
        sanitizeAndValidate(product);

        if (productRepository.existsByProductCode(product.getProductCode())) {
            throw new IllegalArgumentException(
                    "Mã sản phẩm '" + product.getProductCode() + "' đã tồn tại trong kho.");
        }

        LocalDateTime now = LocalDateTime.now();
        product.setCreatedAt(now);
        product.setUpdatedAt(now);

        return productRepository.save(product);
    }

    // Update product
    public Product updateProduct(String id, Product updatedProduct) {
        Product existing = getProductById(id);
        sanitizeAndValidate(updatedProduct);

        String newCode = updatedProduct.getProductCode();
        String existingCode = existing.getProductCode();

        if (!Objects.equals(existingCode, newCode)
                && productRepository.existsByProductCode(newCode)) {
            throw new IllegalArgumentException(
                    "Mã sản phẩm '" + newCode + "' đã tồn tại trong kho.");
        }

        existing.setProductCode(newCode);
        existing.setName(updatedProduct.getName());
        existing.setDescription(updatedProduct.getDescription());
        existing.setCategory(updatedProduct.getCategory());
        existing.setBrand(updatedProduct.getBrand());
        existing.setPrice(updatedProduct.getPrice());
        existing.setQuantity(updatedProduct.getQuantity());
        existing.setUnit(updatedProduct.getUnit());
        existing.setAttributes(updatedProduct.getAttributes());

        if (existing.getCreatedAt() == null) {
            existing.setCreatedAt(LocalDateTime.now());
        }
        existing.setUpdatedAt(LocalDateTime.now());

        return productRepository.save(existing);
    }

    // Quick stock adjustment: in (+), out (-), set (=)
    public Product adjustStock(String id, String actionType, int amount) {
        Product product = getProductById(id);
        String type = normalize(actionType);
        int currentQty = product.getQuantity();
        int newQty;

        switch (type) {
            case "in" -> {
                if (amount <= 0) {
                    throw new IllegalArgumentException("Số lượng nhập kho phải lớn hơn 0.");
                }
                newQty = currentQty + amount;
            }
            case "out" -> {
                if (amount <= 0) {
                    throw new IllegalArgumentException("Số lượng xuất kho phải lớn hơn 0.");
                }
                if (amount > currentQty) {
                    throw new IllegalArgumentException(
                            "Không đủ tồn kho để xuất (" + amount + " > " + currentQty + ").");
                }
                newQty = currentQty - amount;
            }
            case "set" -> {
                if (amount < 0) {
                    throw new IllegalArgumentException("Số lượng tồn kho không thể âm.");
                }
                newQty = amount;
            }
            default -> throw new IllegalArgumentException("Thao tác kho không hợp lệ.");
        }

        product.setQuantity(newQty);
        product.setUpdatedAt(LocalDateTime.now());
        return productRepository.save(product);
    }

    // Delete product
    public void deleteProduct(String id) {
        Product product = getProductById(id);
        productRepository.delete(product);
    }

    // Build dynamic MongoDB attributes map from form inputs
    public Map<String, Object> buildAttributesMap(List<String> keys, List<String> values) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (keys == null) {
            return result;
        }
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i) != null ? keys.get(i).trim() : "";
            String value = (values != null && i < values.size() && values.get(i) != null)
                    ? values.get(i).trim()
                    : "";
            if (!key.isEmpty()) {
                result.put(key, value);
            }
        }
        return result;
    }

    // Export products to CSV with UTF-8 BOM for Vietnamese Excel compatibility
    public String exportToCsv(List<Product> products) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append("Mã sản phẩm,Tên sản phẩm,Danh mục,Thương hiệu,Đơn giá,Số lượng,Đơn vị,Trạng thái,Giá trị tồn kho,Mô tả,Thuộc tính mở rộng,Cập nhật lần cuối\r\n");

        for (Product p : products) {
            double totalValue = p.getPrice() * p.getQuantity();
            String statusVi = switch (p.getStockStatus()) {
                case "Out of Stock" -> "Hết hàng";
                case "Low Stock" -> "Sắp hết hàng";
                default -> "Còn hàng";
            };
            String attrsText = "";
            if (p.getAttributes() != null && !p.getAttributes().isEmpty()) {
                attrsText = p.getAttributes().entrySet().stream()
                        .map(e -> e.getKey() + ": " + Objects.toString(e.getValue(), ""))
                        .collect(Collectors.joining("; "));
            }
            String updatedText = p.getUpdatedAt() != null
                    ? p.getUpdatedAt().format(CSV_DATE_FORMAT)
                    : "";

            sb.append(csvCell(p.getProductCode())).append(',')
                    .append(csvCell(p.getName())).append(',')
                    .append(csvCell(p.getCategory())).append(',')
                    .append(csvCell(p.getBrand())).append(',')
                    .append(p.getPrice()).append(',')
                    .append(p.getQuantity()).append(',')
                    .append(csvCell(p.getUnit())).append(',')
                    .append(csvCell(statusVi)).append(',')
                    .append(totalValue).append(',')
                    .append(csvCell(p.getDescription())).append(',')
                    .append(csvCell(attrsText)).append(',')
                    .append(csvCell(updatedText))
                    .append("\r\n");
        }

        return sb.toString();
    }

    // Search by name
    public List<Product> searchByName(String name) {
        return productRepository.findByNameContainingIgnoreCase(name);
    }

    // Search by product code
    public Product searchByCode(String productCode) {
        return productRepository.findByProductCode(productCode).orElse(null);
    }

    // Filter by category
    public List<Product> getProductsByCategory(String category) {
        return productRepository.findByCategoryIgnoreCase(category);
    }

    // Get low stock products
    public List<Product> getLowStockProducts() {
        return productRepository.findByQuantityLessThanEqual(LOW_STOCK_THRESHOLD);
    }

    // Count products
    public long getTotalProducts() {
        return productRepository.count();
    }

    // Calculate total quantity
    public int getTotalQuantity() {
        return productRepository.findAll()
                .stream()
                .mapToInt(Product::getQuantity)
                .sum();
    }

    private void sanitizeAndValidate(Product product) {
        if (product.getProductCode() == null || product.getProductCode().isBlank()) {
            throw new IllegalArgumentException("Mã sản phẩm không được để trống.");
        }
        if (product.getName() == null || product.getName().isBlank()) {
            throw new IllegalArgumentException("Tên sản phẩm không được để trống.");
        }
        if (product.getPrice() < 0) {
            throw new IllegalArgumentException("Đơn giá không được nhỏ hơn 0.");
        }
        if (product.getQuantity() < 0) {
            throw new IllegalArgumentException("Số lượng tồn kho không được nhỏ hơn 0.");
        }

        product.setProductCode(product.getProductCode().trim());
        product.setName(product.getName().trim());
        product.setDescription(trimOrEmpty(product.getDescription()));
        product.setCategory(trimOrEmpty(product.getCategory()));
        product.setBrand(trimOrEmpty(product.getBrand()));
        product.setUnit(trimOrEmpty(product.getUnit()));
        if (product.getAttributes() == null) {
            product.setAttributes(new LinkedHashMap<>());
        }
    }

    private String trimOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean matchesKeyword(Product p, String keyword) {
        if (keyword.isEmpty()) {
            return true;
        }
        return contains(p.getProductCode(), keyword)
                || contains(p.getName(), keyword)
                || contains(p.getBrand(), keyword)
                || contains(p.getCategory(), keyword)
                || contains(p.getDescription(), keyword);
    }

    private boolean contains(String field, String keyword) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private boolean matchesCategory(Product p, String category) {
        if (category.isEmpty()) {
            return true;
        }
        return p.getCategory() != null
                && p.getCategory().trim().equalsIgnoreCase(category);
    }

    private boolean matchesStatus(Product p, String status) {
        if (status.isEmpty() || "all".equals(status)) {
            return true;
        }
        int qty = p.getQuantity();
        return switch (status) {
            case "in" -> qty > LOW_STOCK_THRESHOLD;
            case "low" -> qty > 0 && qty <= LOW_STOCK_THRESHOLD;
            case "out" -> qty == 0;
            case "alert" -> qty <= LOW_STOCK_THRESHOLD;
            default -> true;
        };
    }

    private Comparator<Product> buildComparator(String sortBy) {
        Comparator<String> strComp = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);
        Comparator<LocalDateTime> dateDesc = Comparator.nullsLast(Comparator.reverseOrder());

        return switch (sortBy) {
            case "name_asc" -> Comparator.comparing(Product::getName, strComp);
            case "name_desc" -> Comparator.comparing(Product::getName, strComp).reversed();
            case "price_asc" -> Comparator.comparingDouble(Product::getPrice);
            case "price_desc" -> Comparator.comparingDouble(Product::getPrice).reversed();
            case "qty_asc" -> Comparator.comparingInt(Product::getQuantity);
            case "qty_desc" -> Comparator.comparingInt(Product::getQuantity).reversed();
            case "code_asc" -> Comparator.comparing(Product::getProductCode, strComp);
            default -> Comparator.comparing(
                    (Product p) -> p.getUpdatedAt() != null ? p.getUpdatedAt() : p.getCreatedAt(),
                    dateDesc
            ).thenComparing(Product::getName, strComp);
        };
    }

    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",") || escaped.contains("\"")
                || escaped.contains("\n") || escaped.contains("\r")) {
            return "\"" + escaped + "\"";
        }
        return escaped;
    }
}
