package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MemberAddressService {
    private final MemberAddressRepository addresses;
    private final MemberRepository members;

    public MemberAddressService(MemberAddressRepository addresses, MemberRepository members) {
        this.addresses = addresses;
        this.members = members;
    }

    public List<CommunityDtos.AddressView> list(Long tenantId, Long memberId) {
        return addresses.findByTenantIdAndMemberIdOrderByIsDefaultDescCreatedAtDesc(tenantId, memberId)
                .stream().map(CommunityDtos.AddressView::from).toList();
    }

    @Transactional
    public CommunityDtos.AddressView create(Long tenantId, Long memberId, CommunityDtos.AddressRequest request) {
        lockMember(tenantId, memberId);
        MemberAddress address = new MemberAddress();
        address.setTenantId(tenantId);
        address.setMemberId(memberId);
        boolean first = addresses.countByTenantIdAndMemberId(tenantId, memberId) == 0;
        apply(address, request, first);
        if (Boolean.TRUE.equals(address.getIsDefault())) clearDefaults(tenantId, memberId, null);
        return CommunityDtos.AddressView.from(addresses.save(address));
    }

    @Transactional
    public CommunityDtos.AddressView update(Long tenantId, Long memberId, Long id,
                                            CommunityDtos.AddressRequest request) {
        lockMember(tenantId, memberId);
        MemberAddress address = addresses.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "收货地址不存在"));
        apply(address, request, false);
        if (Boolean.TRUE.equals(address.getIsDefault())) clearDefaults(tenantId, memberId, id);
        return CommunityDtos.AddressView.from(addresses.save(address));
    }

    @Transactional
    public void delete(Long tenantId, Long memberId, Long id) {
        lockMember(tenantId, memberId);
        MemberAddress address = addresses.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "收货地址不存在"));
        boolean wasDefault = Boolean.TRUE.equals(address.getIsDefault());
        addresses.delete(address);
        if (wasDefault) {
            List<MemberAddress> remaining = addresses.findByTenantIdAndMemberIdOrderByIsDefaultDescCreatedAtDesc(
                    tenantId, memberId);
            if (!remaining.isEmpty()) {
                MemberAddress next = remaining.get(0);
                next.setIsDefault(true);
                addresses.save(next);
            }
        }
    }

    private void apply(MemberAddress address, CommunityDtos.AddressRequest request, boolean first) {
        if (request == null || blank(request.receiverName()) || blank(request.phone()) || blank(request.detail())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "收货人、电话和详细地址不能为空");
        }
        address.setReceiverName(trim(request.receiverName(), 80));
        address.setPhone(trim(request.phone(), 32));
        address.setProvince(trim(request.province(), 40));
        address.setCity(trim(request.city(), 40));
        address.setDistrict(trim(request.district(), 40));
        address.setDetail(trim(request.detail(), 255));
        address.setIsDefault(first || Boolean.TRUE.equals(request.isDefault()));
    }

    private void clearDefaults(Long tenantId, Long memberId, Long exceptId) {
        addresses.findByTenantIdAndMemberIdOrderByIsDefaultDescCreatedAtDesc(tenantId, memberId).stream()
                .filter(item -> !item.getId().equals(exceptId) && Boolean.TRUE.equals(item.getIsDefault()))
                .forEach(item -> {
                    item.setIsDefault(false);
                    addresses.save(item);
                });
    }

    private void lockMember(Long tenantId, Long memberId) {
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
