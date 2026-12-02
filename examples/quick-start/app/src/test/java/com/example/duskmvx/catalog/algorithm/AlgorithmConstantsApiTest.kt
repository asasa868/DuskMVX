package com.example.duskmvx.catalog.algorithm

import com.lzq.dawn.DawnConstants
import com.lzq.dawn.util.regex.RegexConstants
import com.lzq.dawn.util.time.TimeConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * @projectName DuskMVX 快速接入示例
 * @version 0.0.32
 * @description 核对发布 API 清单中的算法常量值及其可用模式。
 */
class AlgorithmConstantsApiTest {
    @Test
    fun timeConstantsExpressEachUnitInMilliseconds() {
        assertEquals(1, TimeConstants.MSEC)
        assertEquals(1_000, TimeConstants.SEC)
        assertEquals(60_000, TimeConstants.MIN)
        assertEquals(3_600_000, TimeConstants.HOUR)
        assertEquals(86_400_000, TimeConstants.DAY)
    }

    @Test
    fun dawnConstantsExposePublishedMemoryAndNetworkValues() {
        val memory = DawnConstants.MemoryConstants
        assertEquals(1, memory.BYTE)
        assertEquals(1024, memory.KB)
        assertEquals(1048576, memory.MB)
        assertEquals(1073741824, memory.GB)

        val network = DawnConstants.NetWorkConstants
        assertEquals(60000L, network.CONNECT_TIMEOUT)
        assertEquals(60000L, network.READ_TIMEOUT)
        assertEquals(60000L, network.WRITE_TIMEOUT)
        assertEquals(30000L, network.CALL_TIMEOUT)
        assertEquals(1000, network.RESPONSE_ANALYZE_CODE)
        assertEquals(1100, network.RESPONSE_BODY_NULL_CODE)
        assertEquals(1200, network.RESPONSE_EXCEPTION_NULL_CODE)
        assertEquals(1300, network.RESPONSE_CODE_NOT_SUCCESS_CODE)
        assertEquals(10000, network.GSON_NULL_CODE)
        assertEquals(10001, network.JSON_IO_CODE)
        assertEquals(10002, network.JSON_PARSE_CODE)
        assertEquals(100, network.HTTP_CONTINUE_CODE)
        assertEquals(101, network.HTTP_SWITCHING_PROTOCOLS_CODE)
        assertEquals(102, network.HTTP_PROCESSING_CODE)
        assertEquals(103, network.HTTP_EARLY_HINTS_CODE)
        assertEquals(200, network.HTTP_OK_CODE)
        assertEquals(201, network.HTTP_CREATED_CODE)
        assertEquals(202, network.HTTP_ACCEPTED_CODE)
        assertEquals(203, network.HTTP_NON_AUTHORITATIVE_INFORMATION_CODE)
        assertEquals(204, network.HTTP_NO_CONTENT_CODE)
        assertEquals(205, network.HTTP_RESET_CONTENT_CODE)
        assertEquals(206, network.HTTP_PARTIAL_CONTENT_CODE)
        assertEquals(207, network.HTTP_MULTI_STATUS_CODE)
        assertEquals(208, network.HTTP_ALREADY_REPORTED_CODE)
        assertEquals(226, network.HTTP_IM_USED_CODE)
        assertEquals(300, network.HTTP_MULTIPLE_CHOICES_CODE)
        assertEquals(301, network.HTTP_MOVED_PERMANENTLY_CODE)
        assertEquals(302, network.HTTP_FOUND_CODE)
        assertEquals(303, network.HTTP_SEE_OTHER_CODE)
        assertEquals(304, network.HTTP_NOT_MODIFIED_CODE)
        assertEquals(305, network.HTTP_USE_PROXY_CODE)
        assertEquals(306, network.HTTP_SWITCH_PROXY_UNUSED_CODE)
        assertEquals(307, network.HTTP_TEMPORARY_REDIRECT_CODE)
        assertEquals(308, network.HTTP_PERMANENT_REDIRECT_CODE)
        assertEquals(400, network.HTTP_BAD_REQUEST_CODE)
        assertEquals(401, network.HTTP_UNAUTHORIZED_CODE)
        assertEquals(402, network.HTTP_PAYMENT_REQUIRED_CODE)
        assertEquals(403, network.HTTP_FORBIDDEN_CODE)
        assertEquals(404, network.HTTP_NOT_FOUND_CODE)
        assertEquals(405, network.HTTP_METHOD_NOT_ALLOWED_CODE)
        assertEquals(406, network.HTTP_NOT_ACCEPTABLE_CODE)
        assertEquals(407, network.HTTP_PROXY_AUTHENTICATION_REQUIRED_CODE)
        assertEquals(408, network.HTTP_REQUEST_TIMEOUT_CODE)
        assertEquals(409, network.HTTP_CONFLICT_CODE)
        assertEquals(410, network.HTTP_GONE_CODE)
        assertEquals(411, network.HTTP_LENGTH_REQUIRED_CODE)
        assertEquals(412, network.HTTP_PRECONDITION_FAILED_CODE)
        assertEquals(413, network.HTTP_PAYLOAD_TOO_LARGE_CODE)
        assertEquals(414, network.HTTP_URI_TOO_LONG_CODE)
        assertEquals(415, network.HTTP_UNSUPPORTED_MEDIA_TYPE_CODE)
        assertEquals(416, network.HTTP_RANGE_NOT_SATISFIABLE_CODE)
        assertEquals(417, network.HTTP_EXPECTATION_FAILED_CODE)
        assertEquals(418, network.HTTP_TEAPOT_CODE)
        assertEquals(421, network.HTTP_MISDIRECTED_REQUEST_CODE)
        assertEquals(422, network.HTTP_UN_PROCESSABLE_ENTITY_CODE)
        assertEquals(423, network.HTTP_LOCKED_CODE)
        assertEquals(424, network.HTTP_FAILED_DEPENDENCY_CODE)
        assertEquals(425, network.HTTP_TOO_EARLY_CODE)
        assertEquals(426, network.HTTP_UPGRADE_REQUIRED_CODE)
        assertEquals(428, network.HTTP_PRECONDITION_REQUIRED_CODE)
        assertEquals(429, network.HTTP_TOO_MANY_REQUESTS_CODE)
        assertEquals(431, network.HTTP_REQUEST_HEADER_FIELDS_TOO_LARGE_CODE)
        assertEquals(451, network.HTTP_UNAVAILABLE_FOR_LEGAL_REASONS_CODE)
        assertEquals(500, network.HTTP_INTERNAL_SERVER_ERROR_CODE)
        assertEquals(501, network.HTTP_NOT_IMPLEMENTED_CODE)
        assertEquals(502, network.HTTP_BAD_GATEWAY_CODE)
        assertEquals(503, network.HTTP_SERVICE_UNAVAILABLE_CODE)
        assertEquals(504, network.HTTP_GATEWAY_TIMEOUT_CODE)
        assertEquals(505, network.HTTP_HTTP_VERSION_NOT_SUPPORTED_CODE)
        assertEquals(506, network.HTTP_VARIANT_ALSO_NEGOTIATES_CODE)
        assertEquals(507, network.HTTP_INSUFFICIENT_STORAGE_CODE)
        assertEquals(508, network.HTTP_LOOP_DETECTED_CODE)
        assertEquals(510, network.HTTP_NOT_EXTENDED_CODE)
        assertEquals(511, network.HTTP_NETWORK_AUTHENTICATION_REQUIRED_CODE)
        assertEquals("application", network.MEDIA_TYPE.type)
        assertEquals("json", network.MEDIA_TYPE.subtype)
        assertEquals("UTF-8", network.UTF_8.name())
    }

    @Test
    fun regexConstantsMatchEveryPublishedPatternValue() {
        assertEquals("^[1]\\d{10}$", RegexConstants.REGEX_MOBILE_SIMPLE)
        assertEquals("^((13[0-9])|(14[579])|(15[0-35-9])|(16[2567])|(17[0-35-8])|(18[0-9])|(19[0-35-9]))\\d{8}$", RegexConstants.REGEX_MOBILE_EXACT)
        assertEquals("^0\\d{2,3}[- ]?\\d{7,8}$", RegexConstants.REGEX_TEL)
        assertEquals("^[1-9]\\d{7}((0\\d)|(1[0-2]))(([0|1|2]\\d)|3[0-1])\\d{3}$", RegexConstants.REGEX_ID_CARD15)
        assertEquals("^[1-9]\\d{5}[1-9]\\d{3}((0\\d)|(1[0-2]))(([0|1|2]\\d)|3[0-1])\\d{3}([0-9Xx])$", RegexConstants.REGEX_ID_CARD18)
        assertEquals("^\\w+([-+.]\\w+)*@\\w+([-.]\\w+)*\\.\\w+([-.]\\w+)*$", RegexConstants.REGEX_EMAIL)
        assertEquals("[a-zA-z]+://[^\\s]*", RegexConstants.REGEX_URL)
        assertEquals("^[\\u4e00-\\u9fa5]+$", RegexConstants.REGEX_ZH)
        assertEquals("^[\\w\\u4e00-\\u9fa5]{6,20}(?<!_)$", RegexConstants.REGEX_USERNAME)
        assertEquals("^(?:(?!0000)[0-9]{4}-(?:(?:0[1-9]|1[0-2])-(?:0[1-9]|1[0-9]|2[0-8])|(?:0[13-9]|1[0-2])-(?:29|30)|(?:0[13578]|1[02])-31)|(?:[0-9]{2}(?:0[48]|[2468][048]|[13579][26])|(?:0[48]|[2468][048]|[13579][26])00)-02-29)$", RegexConstants.REGEX_DATE)
        assertEquals("((2[0-4]\\d|25[0-5]|[01]?\\d\\d?)\\.){3}(2[0-4]\\d|25[0-5]|[01]?\\d\\d?)", RegexConstants.REGEX_IP)
        assertEquals("[^\\x00-\\xff]", RegexConstants.REGEX_DOUBLE_BYTE_CHAR)
        assertEquals("\\n\\s*\\r", RegexConstants.REGEX_BLANK_LINE)
        assertEquals("[1-9][0-9]{4,}", RegexConstants.REGEX_QQ_NUM)
        assertEquals("[1-9]\\d{5}(?!\\d)", RegexConstants.REGEX_CHINA_POSTAL_CODE)
        assertEquals("^(-?[1-9]\\d*)|0$", RegexConstants.REGEX_INTEGER)
        assertEquals("^[1-9]\\d*$", RegexConstants.REGEX_POSITIVE_INTEGER)
        assertEquals("^-[1-9]\\d*$", RegexConstants.REGEX_NEGATIVE_INTEGER)
        assertEquals("^[1-9]\\d*|0$", RegexConstants.REGEX_NOT_NEGATIVE_INTEGER)
        assertEquals("^-[1-9]\\d*|0$", RegexConstants.REGEX_NOT_POSITIVE_INTEGER)
        assertEquals("^-?([1-9]\\d*\\.\\d*|0\\.\\d*[1-9]\\d*|0?\\.0+|0)$", RegexConstants.REGEX_FLOAT)
        assertEquals("^[1-9]\\d*\\.\\d*|0\\.\\d*[1-9]\\d*$", RegexConstants.REGEX_POSITIVE_FLOAT)
        assertEquals("^-[1-9]\\d*\\.\\d*|-0\\.\\d*[1-9]\\d*$", RegexConstants.REGEX_NEGATIVE_FLOAT)
        assertEquals("^[1-9]\\d*\\.\\d*|0\\.\\d*[1-9]\\d*|0?\\.0+|0$", RegexConstants.REGEX_NOT_NEGATIVE_FLOAT)
        assertEquals("^(-([1-9]\\d*\\.\\d*|0\\.\\d*[1-9]\\d*))|0?\\.0+|0$", RegexConstants.REGEX_NOT_POSITIVE_FLOAT)
    }

    @Test
    fun regexConstantPatternsMatchRepresentativeInputs() {
        fun matches(pattern: String, input: String, expected: Boolean) {
            assertEquals(expected, Regex(pattern).matches(input))
        }

        matches(RegexConstants.REGEX_MOBILE_SIMPLE, "13812345678", true)
        matches(RegexConstants.REGEX_MOBILE_SIMPLE, "23812345678", false)
        matches(RegexConstants.REGEX_MOBILE_EXACT, "19912345678", true)
        matches(RegexConstants.REGEX_MOBILE_EXACT, "17012345678", true)
        matches(RegexConstants.REGEX_TEL, "010-12345678", true)
        matches(RegexConstants.REGEX_ID_CARD15, "110105491231002", true)
        matches(RegexConstants.REGEX_ID_CARD18, "11010519491231002X", true)
        matches(RegexConstants.REGEX_EMAIL, "person@example.com", true)
        matches(RegexConstants.REGEX_URL, "https://example.com/path", true)
        matches(RegexConstants.REGEX_ZH, "中文", true)
        matches(RegexConstants.REGEX_USERNAME, "user_01", true)
        matches(RegexConstants.REGEX_USERNAME, "user_", false)
        matches(RegexConstants.REGEX_DATE, "2024-02-29", true)
        matches(RegexConstants.REGEX_DATE, "2023-02-29", false)
        matches(RegexConstants.REGEX_IP, "192.168.1.10", true)
        assertTrue(Regex(RegexConstants.REGEX_DOUBLE_BYTE_CHAR).containsMatchIn("ASCII中文"))
        assertTrue(Regex(RegexConstants.REGEX_BLANK_LINE).containsMatchIn("left\n  \rright"))
        matches(RegexConstants.REGEX_QQ_NUM, "12345", true)
        matches(RegexConstants.REGEX_CHINA_POSTAL_CODE, "100000", true)
        matches(RegexConstants.REGEX_INTEGER, "-42", true)
        matches(RegexConstants.REGEX_POSITIVE_INTEGER, "42", true)
        matches(RegexConstants.REGEX_NEGATIVE_INTEGER, "-42", true)
        matches(RegexConstants.REGEX_NOT_NEGATIVE_INTEGER, "0", true)
        matches(RegexConstants.REGEX_NOT_POSITIVE_INTEGER, "0", true)
        matches(RegexConstants.REGEX_FLOAT, "-12.5", true)
        matches(RegexConstants.REGEX_POSITIVE_FLOAT, "0.25", true)
        matches(RegexConstants.REGEX_NEGATIVE_FLOAT, "-0.25", true)
        matches(RegexConstants.REGEX_NOT_NEGATIVE_FLOAT, "0", true)
        matches(RegexConstants.REGEX_NOT_POSITIVE_FLOAT, "-0.25", true)
    }
}
