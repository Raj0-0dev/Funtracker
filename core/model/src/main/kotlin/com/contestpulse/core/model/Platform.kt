package com.contestpulse.core.model

enum class Platform(
    val displayName: String,
    val shortCode: String,
    val accentColorHex: Long,
) {
    CODEFORCES(displayName = "Codeforces", shortCode = "CF", accentColorHex = 0xFF1F8ACB),
    LEETCODE(displayName = "LeetCode", shortCode = "LC", accentColorHex = 0xFFFFA116),
    CODECHEF(displayName = "CodeChef", shortCode = "CC", accentColorHex = 0xFF7B4B2A),
    ATCODER(displayName = "AtCoder", shortCode = "AC", accentColorHex = 0xFF2B2B2B);

    companion object {
        fun fromWireName(raw: String): Platform? =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
    }
}
