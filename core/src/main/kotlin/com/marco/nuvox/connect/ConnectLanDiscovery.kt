package com.marco.nuvox.connect

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

enum class ConnectNetworkKind(val label: String) {
    WIFI("Wi-Fi"),
    ETHERNET("Ethernet"),
    OTHER_LAN("Red local"),
    VIRTUAL("Virtual / VPN")
}

data class ConnectNetworkInterface(
    val name: String,
    val displayName: String,
    val ip: String,
    val kind: ConnectNetworkKind,
    val priority: Int
) {
    val label: String
        get() = "${kind.label} · $ip (${displayName.ifBlank { name }})"
}

internal data class RawNetworkCandidate(
    val name: String,
    val displayName: String,
    val ip: String,
    val isSiteLocal: Boolean,
    val isLinkLocal: Boolean,
    val isLoopback: Boolean,
    val isUp: Boolean,
    val isVirtual: Boolean = false
)

object ConnectLanDiscovery {
    private val VIRTUAL_KEYWORDS = listOf(
        "vethernet", "wsl", "hyper-v", "hyperv", "docker", "vmware", "vmnet",
        "virtualbox", "vbox", "virtual", "zerotier", "tailscale", "wireguard",
        "nordlynx", "wintun", "tun", "tap", "vpn", "hamachi", "radmin",
        "loopback", "bluetooth", "npcap", "cisco", "anyconnect", "fortinet",
        "openvpn", "proton", "mullvad", "warp", "cloudflare", "teredo", "isatap",
        "km-test", "pseudo", "bridge", "br-"
    )

    private val WIFI_KEYWORDS = listOf(
        "wi-fi", "wifi", "wlan", "wireless", "802.11", "air", "ax200", "ax201",
        "ax210", "ax211", "ac-", "mediatek wi-fi", "realtek 88", "qualcomm atheros"
    )

    private val ETHERNET_KEYWORDS = listOf(
        "ethernet", "eth", "enp", "eno", "ens", "lan", "gigabit", "pcie gbe",
        "realtek pcie", "intel(r) ethernet", "killer e"
    )

    /**
     * Enumera interfaces IPv4 LAN reales activas, priorizando Wi-Fi / Ethernet
     * sobre adaptadores virtuales (WSL, Hyper-V, Docker, VPN, etc.).
     */
    fun detectLanInterfaces(): List<ConnectNetworkInterface> {
        val candidates = mutableListOf<RawNetworkCandidate>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }
            .getOrDefault(emptyList())
        for (iface in interfaces) {
            val isUp = runCatching { iface.isUp }.getOrDefault(false)
            val isLoopback = runCatching { iface.isLoopback }.getOrDefault(false)
            val isVirtual = runCatching { iface.isVirtual }.getOrDefault(false)
            val name = iface.name.orEmpty()
            val displayName = iface.displayName.orEmpty()
            val addrs = runCatching { iface.inetAddresses.toList() }.getOrDefault(emptyList())
            for (addr in addrs) {
                if (addr !is Inet4Address) continue
                candidates += RawNetworkCandidate(
                    name = name,
                    displayName = displayName,
                    ip = addr.hostAddress.orEmpty(),
                    isSiteLocal = addr.isSiteLocalAddress,
                    isLinkLocal = addr.isLinkLocalAddress,
                    isLoopback = isLoopback || addr.isLoopbackAddress,
                    isUp = isUp,
                    isVirtual = isVirtual
                )
            }
        }
        return rankCandidates(candidates)
    }

    internal fun rankCandidates(candidates: List<RawNetworkCandidate>): List<ConnectNetworkInterface> {
        val seenIps = linkedSetOf<String>()
        return candidates
            .asSequence()
            .filter { it.isUp && !it.isLoopback && it.ip.isNotBlank() }
            .filter { it.isSiteLocal || it.isLinkLocal || isCgnat(it.ip) }
            .filter { seenIps.add(it.ip) }
            .map { candidate ->
                val kind = classifyKind(candidate)
                val priority = computePriority(candidate, kind)
                ConnectNetworkInterface(
                    name = candidate.name,
                    displayName = candidate.displayName.ifBlank { candidate.name },
                    ip = candidate.ip,
                    kind = kind,
                    priority = priority
                )
            }
            .sortedWith(
                compareByDescending<ConnectNetworkInterface> { it.priority }
                    .thenBy { it.ip }
            )
            .toList()
    }

    fun selectPreferredInterface(
        interfaces: List<ConnectNetworkInterface>,
        preferredIp: String? = null
    ): ConnectNetworkInterface? {
        if (interfaces.isEmpty()) return null
        val cleanPreferred = preferredIp?.trim().orEmpty()
        if (cleanPreferred.isNotEmpty()) {
            interfaces.firstOrNull { it.ip == cleanPreferred }?.let { return it }
        }
        return interfaces.firstOrNull { it.kind != ConnectNetworkKind.VIRTUAL } ?: interfaces.first()
    }

    private fun classifyKind(candidate: RawNetworkCandidate): ConnectNetworkKind {
        val combined = "${candidate.name} ${candidate.displayName}".lowercase()
        if (candidate.isVirtual || isCgnat(candidate.ip) || VIRTUAL_KEYWORDS.any { combined.contains(it) }) {
            return ConnectNetworkKind.VIRTUAL
        }
        if (WIFI_KEYWORDS.any { combined.contains(it) }) {
            return ConnectNetworkKind.WIFI
        }
        if (ETHERNET_KEYWORDS.any { combined.contains(it) }) {
            return ConnectNetworkKind.ETHERNET
        }
        return ConnectNetworkKind.OTHER_LAN
    }

    private fun computePriority(candidate: RawNetworkCandidate, kind: ConnectNetworkKind): Int {
        var score = when (kind) {
            ConnectNetworkKind.WIFI -> 100
            ConnectNetworkKind.ETHERNET -> 95
            ConnectNetworkKind.OTHER_LAN -> 60
            ConnectNetworkKind.VIRTUAL -> 10
        }
        val ip = candidate.ip
        if (ip.startsWith("192.168.")) score += 20
        else if (ip.startsWith("10.")) score += 12
        else if (ip.startsWith("172.")) score += 5

        if (candidate.isLinkLocal || ip.startsWith("169.254.")) score -= 50
        if (isCgnat(ip)) score -= 40
        // Common WSL / Hyper-V default switches often use 172.16-31.x.1
        if (kind == ConnectNetworkKind.VIRTUAL && ip.endsWith(".1")) score -= 10
        return score
    }

    private fun isCgnat(ip: String): Boolean {
        val parts = ip.split('.')
        if (parts.size != 4) return false
        val first = parts[0].toIntOrNull() ?: return false
        val second = parts[1].toIntOrNull() ?: return false
        return first == 100 && second in 64..127
    }

    fun isValidIpv4(ip: String): Boolean {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.length in 1..3 && part.all(Char::isDigit) && (part.toIntOrNull() ?: -1) in 0..255
        }
    }
}
