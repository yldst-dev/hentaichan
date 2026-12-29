package com.hentaichan.app.domain.model

enum class MasterFilterPreset(
    val label: String,
    val description: String,
    val blockedTags: Set<String>,
) {
    GAY_BL(
        label = "게이물 · BL",
        description = "야오이, 남성 전용, 여장남자 태그 차단",
        blockedTags = setOf(
            "male:yaoi",
            "male:males_only",
            "male:tomgirl",
            "male:josou_seme",
            "male:crossdressing",
        ),
    ),
    SCAT(
        label = "스캇물 · 배설",
        description = "스캇, 방귀, 기저귀, 관장, 음뇨 태그 차단",
        blockedTags = setOf(
            "female:scat",
            "male:scat",
            "female:scat_insertion",
            "female:coprophagia",
            "male:coprophagia",
            "female:farting",
            "male:farting",
            "female:diaper",
            "male:diaper",
            "female:enema",
            "male:enema",
            "female:piss_drinking",
            "male:piss_drinking",
        ),
    ),
    NTR(
        label = "네토라레 · 불륜",
        description = "NTR, 불륜 관련 태그 차단",
        blockedTags = setOf(
            "female:netorare",
            "male:netorare",
            "female:cheating",
            "male:cheating",
        ),
    ),
    GORE_RYONA(
        label = "고어 · 료나",
        description = "고어, 료나, 절단, 스너프 태그 차단",
        blockedTags = setOf(
            "female:guro",
            "male:guro",
            "female:ryona",
            "male:ryona",
            "female:snuff",
            "male:snuff",
            "female:amputee",
            "male:amputee",
            "female:cannibalism",
            "male:cannibalism",
            "female:necrophilia",
            "male:necrophilia",
        ),
    ),
    BESTIALITY_INSECT(
        label = "수간 · 충간",
        description = "수간, 곤충, 벌레, 기생충 태그 차단",
        blockedTags = setOf(
            "female:bestiality",
            "male:bestiality",
            "female:insect",
            "male:insect",
            "female:worm",
            "male:worm",
            "female:parasite",
            "male:parasite",
        ),
    ),
    FUTANARI(
        label = "후타나리",
        description = "후타나리 관련 태그 차단",
        blockedTags = setOf(
            "female:futanari",
            "female:dickgirl_on_dickgirl",
            "female:dickgirl_on_female",
            "male:dickgirl_on_male",
            "female:dickgirls_only",
        ),
    ),
    FURRY(
        label = "퍼리 · 수인",
        description = "퍼리(수인) 태그 차단",
        blockedTags = setOf(
            "female:furry",
            "male:furry",
        ),
    ),
    AI_GENERATED(
        label = "AI 생성",
        description = "AI 생성 이미지 작품 차단",
        blockedTags = setOf(
            "other:ai_generated",
        ),
    );

    companion object {
        fun collectBlockedTags(enabled: Set<MasterFilterPreset>): Set<String> {
            if (enabled.isEmpty()) return emptySet()
            return buildSet {
                enabled.forEach { preset -> addAll(preset.blockedTags) }
            }
        }
    }
}
