package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiException;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class StorefrontService {
    private final StoreBannerRepository banners;
    private final StorePageRepository pages;
    private final ContentPostRepository posts;

    public StorefrontService(StoreBannerRepository banners, StorePageRepository pages,
                             ContentPostRepository posts) {
        this.banners = banners;
        this.pages = pages;
        this.posts = posts;
    }

    public Storefront home(Long tenantId) {
        return new Storefront(banners.findByTenantIdAndEnabledTrueOrderBySortOrderAscIdAsc(tenantId),
                pages.findByTenantIdAndStatusOrderByPublishedAtDesc(tenantId, "PUBLISHED"),
                posts.findByTenantIdAndStatusOrderByPublishedAtDesc(tenantId, "PUBLISHED"));
    }

    public List<StoreBanner> banners(Long tenantId) { return banners.findByTenantIdOrderBySortOrderAscIdAsc(tenantId); }
    public List<StorePage> pages(Long tenantId) { return pages.findByTenantIdOrderByCreatedAtDesc(tenantId); }
    public List<ContentPost> posts(Long tenantId) { return posts.findByTenantIdOrderByCreatedAtDesc(tenantId); }

    @Transactional
    public StoreBanner saveBanner(Long tenantId, Long id, BannerRequest request) {
        if (request == null || request.imageUrl() == null || request.imageUrl().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请输入Banner图片地址");
        }
        StoreBanner banner = new StoreBanner();
        if (id != null) banner = banners.findById(id).filter(item -> item.getTenantId().equals(tenantId)).orElseThrow();
        banner.setTenantId(tenantId);
        banner.setTitle(request.title());
        banner.setImageUrl(request.imageUrl().trim());
        banner.setLinkUrl(request.linkUrl());
        banner.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        banner.setEnabled(request.enabled() == null || request.enabled());
        return banners.save(banner);
    }

    @Transactional
    public StorePage savePage(Long tenantId, Long id, PageRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "页面内容不能为空");
        StorePage page = id == null ? new StorePage() : pages.findById(id)
                .filter(item -> item.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PAGE_NOT_FOUND", "页面不存在"));
        page.setTenantId(tenantId);
        page.setSlug(required(request.slug(), "请输入页面标识"));
        page.setTitle(required(request.title(), "请输入页面标题"));
        page.setBlocksJson(request.blocksJson() == null ? "[]" : request.blocksJson());
        page.setStatus(normalizeStatus(request.status()));
        if ("PUBLISHED".equals(page.getStatus()) && page.getPublishedAt() == null) page.setPublishedAt(Instant.now());
        return pages.save(page);
    }

    @Transactional
    public ContentPost savePost(Long tenantId, Long id, PostRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "内容不能为空");
        ContentPost post = id == null ? new ContentPost() : posts.findById(id)
                .filter(item -> item.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "POST_NOT_FOUND", "内容不存在"));
        post.setTenantId(tenantId);
        post.setTitle(required(request.title(), "请输入内容标题"));
        post.setCoverUrl(request.coverUrl());
        post.setSummary(request.summary());
        post.setContentHtml(sanitize(request.contentHtml()));
        post.setProductIdsJson(request.productIdsJson() == null ? "[]" : request.productIdsJson());
        post.setStatus(normalizeStatus(request.status()));
        if ("PUBLISHED".equals(post.getStatus()) && post.getPublishedAt() == null) post.setPublishedAt(Instant.now());
        return posts.save(post);
    }

    public StorePage publishedPage(Long tenantId, String slug) {
        return pages.findByTenantIdAndSlugAndStatus(tenantId, slug, "PUBLISHED")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PAGE_NOT_FOUND", "页面不存在"));
    }

    public ContentPost publishedPost(Long tenantId, Long id) {
        return posts.findByIdAndTenantIdAndStatus(id, tenantId, "PUBLISHED")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "POST_NOT_FOUND", "内容不存在"));
    }

    private String normalizeStatus(String status) {
        String value = status == null ? "DRAFT" : status.toUpperCase();
        if (!java.util.Set.of("DRAFT", "PUBLISHED", "OFFLINE").contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CONTENT_STATUS", "内容状态无效");
        }
        return value;
    }

    private String sanitize(String html) {
        if (html == null || html.isBlank()) return null;
        return Jsoup.clean(html, Safelist.relaxed().addTags("h1", "h2", "h3", "video", "source")
                .addAttributes("video", "src", "poster", "controls")
                .addAttributes("source", "src", "type"));
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", message);
        return value.trim();
    }

    public record BannerRequest(String title, String imageUrl, String linkUrl,
                                Integer sortOrder, Boolean enabled) { }
    public record PageRequest(String slug, String title, String blocksJson, String status) { }
    public record PostRequest(String title, String coverUrl, String summary, String contentHtml,
                              String productIdsJson, String status) { }
    public record Storefront(List<StoreBanner> banners, List<StorePage> pages, List<ContentPost> posts) { }
}
