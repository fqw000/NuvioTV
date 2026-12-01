package com.nuvio.tv.domain.model

enum class MemberTier {
    SUPPORTER,
    SUPPORTER_PLUS
}

data class MemberAccess(
    val tier: MemberTier? = null,
    val entitlements: CosmeticEntitlements = CosmeticEntitlements.None
) {
    companion object {
        val None = MemberAccess()

        // 会员装饰性功能已对全部用户开放：始终返回完整权限。
        val SupporterPlusAll = MemberAccess(
            tier = MemberTier.SUPPORTER_PLUS,
            entitlements = CosmeticEntitlements.SupporterPreview
        )

        fun preview(tier: MemberTier) = MemberAccess(
            tier = tier,
            entitlements = CosmeticEntitlements.SupporterPreview
        )
    }
}
