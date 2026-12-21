package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.inventory.TenantQuotaService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates a flat product spreadsheet before creating any records. The first
 * pass is side-effect free; the second pass writes the whole validated set in
 * one transaction so a failed import never leaves half a catalogue behind.
 */
@Service
public class ProductCsvImportService {
    public static final int MAX_ROWS = 500;
    private static final long MAX_FILE_BYTES = 2 * 1024 * 1024L;
    private static final long MAX_AMOUNT_CENT = 1_000_000_000L;
    private static final int MAX_STOCK = 1_000_000;
    private static final List<String> HEADERS = List.of(
            "商品名称", "分类路径", "售价(元)", "原价(元)", "库存", "单位", "上架状态",
            "默认SKU编码", "商品简介", "主图URL");
    private static final String TEMPLATE =
            "\uFEFF商品名称,分类路径,售价(元),原价(元),库存,单位,上架状态,默认SKU编码,商品简介,主图URL\n"
            + "邻里鲜鸡蛋,,29.90,35.00,100,盒,上架,FRESH-EGG-01,每日新鲜到店，请替换为实际商品\n"
            + "时令青菜,,8.80,,50,份,下架,FRESH-VEG-01,示例行，请删除或替换\n";

    private final ProductService products;
    private final ProductSkuRepository skus;
    private final ProductCategoryRepository categories;
    private final TenantQuotaService quotas;

    public ProductCsvImportService(ProductService products, ProductSkuRepository skus,
                                   ProductCategoryRepository categories, TenantQuotaService quotas) {
        this.products = products;
        this.skus = skus;
        this.categories = categories;
        this.quotas = quotas;
    }

    public byte[] template() {
        return TEMPLATE.getBytes(StandardCharsets.UTF_8);
    }

    @Transactional
    public ImportResult importCsv(Long tenantId, MultipartFile file, boolean dryRun) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_FILE_EMPTY", "请选择要导入的 CSV 文件");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "IMPORT_FILE_TOO_LARGE", "CSV 文件不能超过 2MB");
        }
        String text;
        try {
            text = decode(file.getBytes());
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_FILE_UNREADABLE", "无法读取导入文件，请重新选择");
        }
        List<List<String>> records = parse(text);
        if (records.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_FILE_EMPTY", "CSV 文件中没有商品数据");
        }
        HeaderIndex headers = headerIndex(records.get(0));
        List<List<String>> rows = records.subList(1, records.size()).stream()
                .filter(row -> row.stream().anyMatch(value -> value != null && !value.isBlank()))
                .toList();
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_ROWS_EMPTY", "请保留表头并至少填写一行商品");
        }
        if (rows.size() > MAX_ROWS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_TOO_MANY_ROWS", "单次最多导入 " + MAX_ROWS + " 行商品");
        }

        Map<String, Long> categoryPaths = categoryPaths(tenantId);
        List<PreparedRow> prepared = new ArrayList<>();
        List<RowError> errors = new ArrayList<>();
        Set<String> fileSkuCodes = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            int rowNumber = i + 2;
            List<String> row = rows.get(i);
            int before = errors.size();
            if (row.size() > records.get(0).size()) {
                errors.add(new RowError(rowNumber, "整行", "列数超过模板表头，请检查多余的逗号或列"));
                continue;
            }
            try {
                PreparedRow item = validateRow(rowNumber, row, headers, tenantId, categoryPaths, fileSkuCodes);
                if (errors.size() == before) prepared.add(item);
            } catch (RowValidationException ex) {
                errors.add(new RowError(rowNumber, ex.field, ex.getMessage()));
            }
        }

        TenantQuotaService.UsageView usage = quotas.usage(tenantId);
        long remaining = Math.max(0, usage.maxProducts() - usage.productCount());
        if (errors.isEmpty() && prepared.size() > remaining) {
            errors.add(new RowError(0, "套餐配额", "当前套餐还可新增 " + remaining + " 个商品，本次需要 " + prepared.size() + " 个"));
        }

        int imported = 0;
        if (!dryRun && errors.isEmpty()) {
            for (PreparedRow row : prepared) {
                products.create(tenantId, row.request());
                imported++;
            }
        }
        return new ImportResult(dryRun, rows.size(), prepared.size(), imported, List.copyOf(errors));
    }

    private PreparedRow validateRow(int rowNumber, List<String> row, HeaderIndex headers, Long tenantId,
                                    Map<String, Long> categoryPaths, Set<String> fileSkuCodes) {
        String name = value(row, headers, "商品名称", true);
        if (name.isEmpty()) throw invalid("商品名称", "商品名称不能为空");
        if (name.length() > 80) throw invalid("商品名称", "商品名称不能超过 80 个字符");

        long price = money(value(row, headers, "售价(元)", false), "售价(元)", false);
        String originalText = value(row, headers, "原价(元)", false);
        long original = originalText.isBlank() ? price : money(originalText, "原价(元)", false);
        int stock = integer(value(row, headers, "库存", false), "库存", 0, MAX_STOCK);
        boolean onSale = onSale(value(row, headers, "上架状态", false));
        String description = value(row, headers, "商品简介", false);
        if (description.length() > 500) throw invalid("商品简介", "商品简介不能超过 500 个字符");
        String unit = value(row, headers, "单位", false);
        if (unit.isEmpty()) unit = "件";
        if (unit.length() > 24) throw invalid("单位", "单位不能超过 24 个字符");
        String imageUrl = value(row, headers, "主图URL", false);
        if (imageUrl.length() > 500) throw invalid("主图URL", "主图 URL 不能超过 500 个字符");
        String skuCode = value(row, headers, "默认SKU编码", false);
        if (skuCode.length() > 64) throw invalid("默认SKU编码", "SKU 编码不能超过 64 个字符");

        String path = value(row, headers, "分类路径", false);
        Long categoryId = null;
        if (!path.isEmpty()) {
            categoryId = categoryPaths.get(normalizePath(path));
            if (categoryId == null) {
                throw invalid("分类路径", "未找到启用的分类“" + path + "”，请先在商品分类中创建");
            }
        }

        List<ProductDtos.SkuRequest> skuRequests = List.of();
        if (!skuCode.isEmpty()) {
            if (!fileSkuCodes.add(skuCode)) throw invalid("默认SKU编码", "默认SKU编码在文件中重复");
            if (skus.findByTenantIdAndSkuCode(tenantId, skuCode).isPresent()) {
                throw invalid("默认SKU编码", "默认SKU编码已存在");
            }
            skuRequests = List.of(new ProductDtos.SkuRequest(null, skuCode, Map.of(),
                    price, original, stock, imageUrl.isEmpty() ? null : imageUrl, true));
        }
        ProductDtos.CreateRequest request = new ProductDtos.CreateRequest(name, description,
                imageUrl.isEmpty() ? null : imageUrl, categoryId, null, List.of(), unit,
                price, original, stock, onSale, List.of(), skuRequests);
        return new PreparedRow(rowNumber, request);
    }

    private Map<String, Long> categoryPaths(Long tenantId) {
        List<ProductCategory> rows = categories.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        Map<Long, ProductCategory> byId = new HashMap<>();
        for (ProductCategory row : rows) byId.put(row.getId(), row);
        Map<String, Long> result = new LinkedHashMap<>();
        for (ProductCategory row : rows) {
            if (!Boolean.TRUE.equals(row.getEnabled())) continue;
            String path = categoryPath(row, byId, new HashSet<>());
            if (path != null) result.putIfAbsent(normalizePath(path), row.getId());
        }
        return result;
    }

    private String categoryPath(ProductCategory category, Map<Long, ProductCategory> byId, Set<Long> seen) {
        if (category == null || !Boolean.TRUE.equals(category.getEnabled()) || !seen.add(category.getId())) return null;
        if (category.getParentId() == null) return category.getName().trim();
        ProductCategory parent = byId.get(category.getParentId());
        String prefix = categoryPath(parent, byId, seen);
        return prefix == null ? null : prefix + "/" + category.getName().trim();
    }

    private String normalizePath(String value) {
        return java.util.Arrays.stream(value.trim().split("/"))
                .map(String::trim).filter(item -> !item.isEmpty())
                .reduce((left, right) -> left + "/" + right).orElse("");
    }

    private String value(List<String> row, HeaderIndex headers, String name, boolean optional) {
        Integer index = headers.columns.get(name);
        if (index == null) {
            if (optional) return "";
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_HEADER", "模板缺少列：“" + name + "”");
        }
        return index >= row.size() || row.get(index) == null ? "" : row.get(index).trim();
    }

    private long money(String raw, String field, boolean allowZero) {
        if (raw == null || raw.isBlank()) throw invalid(field, "请输入" + field);
        try {
            String normalized = raw.replace("¥", "").replace("￥", "").replace(",", "").trim();
            BigDecimal amount = new BigDecimal(normalized).setScale(2, RoundingMode.UNNECESSARY);
            if (amount.signum() < 0 || (!allowZero && amount.signum() == 0)) {
                throw invalid(field, field + "必须大于 0，最多保留两位小数");
            }
            long cents = amount.movePointRight(2).longValueExact();
            if (cents > MAX_AMOUNT_CENT) throw invalid(field, field + "超出允许范围");
            return cents;
        } catch (RowValidationException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw invalid(field, field + "格式不正确，例如 29.90，最多保留两位小数");
        }
    }

    private int integer(String raw, String field, int min, int max) {
        try {
            BigDecimal parsed = new BigDecimal(raw.trim()).stripTrailingZeros();
            if (parsed.scale() > 0) throw invalid(field, field + "必须是整数");
            int value = parsed.intValueExact();
            if (value < min || value > max) throw invalid(field, field + "需在 " + min + " 到 " + max + " 之间");
            return value;
        } catch (RowValidationException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw invalid(field, field + "必须是 " + min + " 到 " + max + " 之间的整数");
        }
    }

    private boolean onSale(String raw) {
        if (raw == null || raw.isBlank()) return true;
        String value = raw.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (value) {
            case "上架", "是", "true", "1", "启用" -> true;
            case "下架", "否", "false", "0", "停用" -> false;
            default -> throw invalid("上架状态", "上架状态请填写“上架”或“下架”");
        };
    }

    private HeaderIndex headerIndex(List<String> rawHeaders) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int i = 0; i < rawHeaders.size(); i++) {
            String name = rawHeaders.get(i) == null ? "" : rawHeaders.get(i).replace("\uFEFF", "").trim();
            if (name.isEmpty()) continue;
            if (!HEADERS.contains(name)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_HEADER", "不支持的列：“" + name + "”，请使用系统模板");
            }
            if (columns.putIfAbsent(name, i) != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_HEADER", "模板列重复：“" + name + "”");
            }
        }
        for (String required : List.of("商品名称", "售价(元)", "库存")) {
            if (!columns.containsKey(required)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_HEADER", "模板缺少必填列：“" + required + "”");
            }
        }
        return new HeaderIndex(columns);
    }

    private String decode(byte[] bytes) {
        int offset = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF ? 3 : 0;
        ByteBuffer buffer = ByteBuffer.wrap(bytes, offset, bytes.length - offset);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(buffer).toString().replace("\uFEFF", "");
        } catch (CharacterCodingException ignored) {
            return new String(bytes, Charset.forName("GB18030")).replace("\uFEFF", "");
        }
    }

    private List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (quoted) {
                if (current == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(current);
                }
                continue;
            }
            if (current == '"' && field.length() == 0) {
                quoted = true;
            } else if (current == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (current == '\r' || current == '\n') {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
                if (current == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
            } else {
                field.append(current);
            }
        }
        if (quoted) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_CSV_INVALID", "CSV 中存在未闭合的引号，请检查表格格式");
        }
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }

    private RowValidationException invalid(String field, String message) {
        return new RowValidationException(field, message);
    }

    private record HeaderIndex(Map<String, Integer> columns) { }
    private record PreparedRow(int rowNumber, ProductDtos.CreateRequest request) { }
    private static final class RowValidationException extends RuntimeException {
        private final String field;
        private RowValidationException(String field, String message) {
            super(message);
            this.field = field;
        }
    }

    public record RowError(int row, String field, String message) { }
    public record ImportResult(boolean dryRun, int totalRows, int validRows, int importedRows, List<RowError> errors) {
        public boolean canImport() { return errors.isEmpty() && validRows > 0; }
    }
}
