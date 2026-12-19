package com.v2ray.ang.mpp

import com.v2ray.ang.dto.entities.MppPathConfig
import com.v2ray.ang.dto.entities.MppProfileConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MppPathParserTest {

    @Test
    fun parsesCompleteCanonicalTcpAndQuicGrammar() {
        val parsedTcp = MppPathParser.parse(
            "tcp://edge.example:7000-7999?source-address=192.0.2.10&" +
                    "initial-srtt-s=0.020&initial-rttvar-s=0.005&initial-rate-mbps=30&" +
                    "max-tcp-carriers=5&port-rotation-interval-s=45&" +
                    "backup=true&expensive=false&allow-bulk=false&control-only=true&" +
                    "allow-datagrams=false"
        )
        assertNotNull(parsedTcp)
        val tcp = parsedTcp!!
        assertEquals(MppPathUnderlay.TCP, tcp.underlay)
        assertEquals("edge.example", tcp.host)
        assertEquals(7000, tcp.firstPort)
        assertEquals(7999, tcp.lastPort)
        assertEquals(5, tcp.tcpCarrierMax)
        assertEquals(5, MppPathParser.carrierSlots(listOf(tcp)))
        assertEquals("source-address", tcp.options.first().key)
        assertEquals("allow-datagrams", tcp.options.last().key)

        val parsedQuic = MppPathParser.parse(
            "quic://[2001:db8::10]:7443?initial-rttvar-s=0&" +
                    "loss-compensation-percent=10.125&" +
                    "initial-rate=unlimited&max-datagram-payload-bytes=65000&" +
                    "backup=false&expensive=true&allow-bulk=true&control-only=false"
        )
        assertNotNull(parsedQuic)
        val quic = parsedQuic!!
        assertEquals(MppPathUnderlay.QUIC, quic.underlay)
        assertEquals("2001:db8::10", quic.host)
        assertEquals(7443, quic.firstPort)
        assertEquals(1, MppPathParser.carrierSlots(listOf(quic)))
    }

    @Test
    fun queryVocabularyMatchesTheNativeSixteenKeys() {
        assertEquals(
            listOf(
                "source-address",
                "initial-srtt-s",
                "initial-rttvar-s",
                "initial-rate-bps",
                "initial-rate-kbps",
                "initial-rate-mbps",
                "initial-rate",
                "loss-compensation-percent",
                "max-datagram-payload-bytes",
                "max-tcp-carriers",
                "port-rotation-interval-s",
                "backup",
                "expensive",
                "allow-bulk",
                "control-only",
                "allow-datagrams",
            ),
            MppPathParser.QUERY_KEYS.toList(),
        )
    }

    @Test
    fun rejectsNoncanonicalSchemesHostsPortsAndRanges() {
        val invalid = listOf(
            "edge.example:443",
            "udp://edge.example:443",
            "TCP://edge.example:443",
            "tcp://edge.example:0",
            "tcp://edge.example:0443",
            "tcp://edge.example:+443",
            "tcp://edge.example:443-443",
            "tcp://edge.example:444-443",
            "tcp://edge.example:443-0444",
            "tcp://edge.example:443-",
            "tcp://edge.example:-444",
            "tcp://edge.example:443-444-445",
            "quic://2001:db8::1:443",
            "quic://[edge.example]:443",
            "quic://[2001:db8::1:443",
            " tcp://edge.example:443",
            "tcp://edge.example:443 ",
        )
        invalid.forEach { endpoint -> assertNull(MppPathParser.parse(endpoint), endpoint) }
    }

    @Test
    fun rejectsMissingUnknownDuplicateAndInapplicableOptions() {
        val invalid = listOf(
            "tcp://edge.example:443?",
            "tcp://edge.example:443?&backup=true",
            "tcp://edge.example:443?unknown=true",
            "tcp://edge.example:443?source-address=01.2.3.4",
            "tcp://edge.example:443?source-address=not-an-ip",
            "tcp://edge.example:443?initial-srtt-s=0",
            "tcp://edge.example:443?initial-srtt-s=0.001&initial-srtt-s=0.002",
            "tcp://edge.example:443?loss-compensation-percent=10",
            "quic://edge.example:443?loss-compensation-percent=100",
            "quic://edge.example:443?loss-compensation-percent=1.23456",
            "tcp://edge.example:443?initial-rate-bps=1&initial-rate=unknown",
            "tcp://edge.example:443?initial-rate-mbps=18446744073710",
            "tcp://edge.example:443?max-tcp-carriers=0",
            "tcp://edge.example:443?max-tcp-carriers=65536",
            "tcp://edge.example:443?max-tcp-carriers=1-3",
            "tcp://edge.example:443?max-datagram-payload-bytes=1400",
            "quic://edge.example:443?max-tcp-carriers=3",
            "quic://edge.example:443?allow-datagrams=true",
            "quic://edge.example:443?allow-datagrams=false",
            "quic://edge.example:443?max-datagram-payload-bytes=511",
            "quic://edge.example:443?max-datagram-payload-bytes=65001",
            "tcp://edge.example:443?port-rotation-interval-s=5",
            "quic://edge.example:443?port-rotation-interval-s=5",
            "quic://edge.example:443-444?port-rotation-interval-s=4.999",
            "quic://edge.example:443?initial-srtt-s=0.0005",
        )
        invalid.forEach { endpoint -> assertNull(MppPathParser.parse(endpoint), endpoint) }

        for (boolean in listOf(
            "backup",
            "expensive",
            "allow-bulk",
            "control-only",
            "allow-datagrams",
        )) {
            assertNull(MppPathParser.parse("tcp://edge.example:443?$boolean"))
            assertNull(MppPathParser.parse("tcp://edge.example:443?$boolean=yes"))
            assertNull(
                MppPathParser.parse(
                    "tcp://edge.example:443?$boolean=true&$boolean=false"
                )
            )
        }
    }

    @Test
    fun acceptsNativeNumericBoundariesAndDefaults() {
        assertNotNull(MppPathParser.parse("tcp://edge.example:443?initial-rate-bps=+1"))
        assertNotNull(MppPathParser.parse("tcp://edge.example:443?initial-rttvar-s=000"))
        assertNotNull(
            MppPathParser.parse(
                "tcp://edge.example:443?initial-srtt-s=4294967.295&" +
                        "initial-rate-bps=18446744073709551615&max-tcp-carriers=65535"
            )
        )
        assertNotNull(
            MppPathParser.parse(
                "quic://edge.example:443-444?max-datagram-payload-bytes=512&" +
                        "port-rotation-interval-s=4294967.295&" +
                        "loss-compensation-percent=99.9999"
            )
        )
        assertNull(MppPathParser.parse("tcp://edge.example:443")!!.tcpCarrierMax)
    }

    @Test
    fun rejectsEveryPreviousOptionSpelling() {
        val previousKeys = listOf(
            "source-ip",
            "initial-srtt-ms",
            "initial-rttvar-ms",
            "srtt-ms",
            "jitter-ms",
            "rate-bps",
            "rate-kbps",
            "rate-mbps",
            "rate",
            "datagram-payload-limit",
            "tcp-carriers",
            "port-hop-interval-ms",
            "port-rotation-interval-ms",
            "bulk-allowed",
            "probe-only",
            "no-udp",
        )
        previousKeys.forEach { key ->
            assertNull(MppPathParser.parse("tcp://edge.example:443?$key=true"), key)
        }
    }

    @Test
    fun validatorAcceptsOrderedPathsAndRejectsIdentityOrOldUriErrors() {
        val paths = listOf(
            MppPathConfig("wifi", "tcp://wifi.example:7443?max-tcp-carriers=4"),
            MppPathConfig("mobile", "quic://mobile.example:7443?expensive=true"),
            MppPathConfig(
                "backup",
                "tcp://backup.example:8443?backup=true&max-tcp-carriers=1",
            ),
        )
        assertNull(MppProfileValidator.validate(validConfig(paths)))
        assertEquals(
            MppValidationError.PATH_NAME,
            MppProfileValidator.validate(validConfig(paths + paths.first())),
        )
        assertEquals(
            MppValidationError.PATH_NAME,
            MppProfileValidator.validate(
                validConfig(listOf(MppPathConfig("Not-Canonical", "tcp://edge.example:7443")))
            ),
        )
        assertEquals(
            MppValidationError.PATH_ENDPOINT,
            MppProfileValidator.validate(
                validConfig(listOf(MppPathConfig("old-uri", "udp://edge.example:7443")))
            ),
        )
        assertEquals(
            MppValidationError.PATH_REQUIRED,
            MppProfileValidator.validate(validConfig(emptyList())),
        )
    }

    @Test
    fun validatorEnforcesEntryAndEffectiveCarrierSlotLimits() {
        val sixtyFourQuicPaths = (1..64).map { index ->
            MppPathConfig("quic-$index", "quic://edge-$index.example:7443")
        }
        assertNull(MppProfileValidator.validate(validConfig(sixtyFourQuicPaths)))
        assertEquals(
            MppValidationError.PATH_COUNT,
            MppProfileValidator.validate(
                validConfig(
                    sixtyFourQuicPaths + MppPathConfig(
                        "quic-65",
                        "quic://edge-65.example:7443",
                    )
                )
            ),
        )

        assertNull(
            MppProfileValidator.validate(
                validConfig(
                    listOf(
                        MppPathConfig("tcp", "tcp://edge.example:7443?max-tcp-carriers=63"),
                        MppPathConfig("quic", "quic://edge.example:7443"),
                    )
                )
            )
        )
        assertEquals(
            MppValidationError.PATH_CARRIER_LIMIT,
            MppProfileValidator.validate(
                validConfig(
                    listOf(
                        MppPathConfig("tcp", "tcp://edge.example:7443?max-tcp-carriers=64"),
                        MppPathConfig("quic", "quic://edge.example:7443"),
                    )
                )
            ),
        )
    }

    @Test
    fun omittedCountsUseTheCompleteSetOfRegularTcpEndpoints() {
        fun tcp(suffix: String = "") = requireNotNull(MppPathParser.parse("tcp://edge.example:443$suffix"))
        val regular = tcp("?backup=false&control-only=false")
        val backup = tcp("?backup=true")
        val control = tcp("?control-only=true")
        val explicitFive = tcp("?max-tcp-carriers=5")
        val expensive = tcp("?expensive=true&allow-bulk=false")
        val quic = requireNotNull(MppPathParser.parse("quic://quic.example:443"))

        assertEquals(0, MppPathParser.carrierSlots(emptyList()))
        assertEquals(3, MppPathParser.carrierSlots(listOf(regular)))
        assertEquals(6, MppPathParser.carrierSlots(listOf(regular, backup, control, quic)))
        assertEquals(2, MppPathParser.carrierSlots(listOf(backup, control)))
        assertEquals(2, MppPathParser.carrierSlots(listOf(regular, expensive)))
        assertEquals(6, MppPathParser.carrierSlots(listOf(explicitFive, regular)))
        assertEquals(6, MppPathParser.carrierSlots(listOf(regular, explicitFive)))
        assertEquals(8, MppPathParser.carrierSlots(listOf(regular, tcp("?backup=true&max-tcp-carriers=5"))))
    }

    @Test
    fun addingASecondRegularTcpCanBringAProfileWithinTheSlotLimit() {
        val paths = (1..62).map { MppPathConfig("q$it", "quic://q$it.example:443") } +
                MppPathConfig("t1", "tcp://primary.example:443")
        assertEquals(MppValidationError.PATH_CARRIER_LIMIT, MppProfileValidator.validate(validConfig(paths)))
        val expanded = paths + MppPathConfig("t2", "tcp://secondary.example:443")
        assertNull(MppProfileValidator.validate(validConfig(expanded)))
        assertNull(MppProfileValidator.validate(validConfig(expanded.reversed())))
    }

    private fun validConfig(paths: List<MppPathConfig>) = MppProfileConfig(
        paths = paths,
        credentialSecret = "0123456789abcdef0123456789abcdef",
        pinnedCertificatePem = """
            -----BEGIN CERTIFICATE-----
            ZHVtbXk=
            -----END CERTIFICATE-----
        """.trimIndent(),
    )
}
