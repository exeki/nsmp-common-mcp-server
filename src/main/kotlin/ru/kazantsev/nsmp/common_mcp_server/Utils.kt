package ru.kazantsev.nsmp.common_mcp_server

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import java.text.SimpleDateFormat

val json: ObjectMapper = ObjectMapper()
    .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    .setDateFormat(SimpleDateFormat("yyyy-MM-dd HH:mm:ss").apply { isLenient = false })