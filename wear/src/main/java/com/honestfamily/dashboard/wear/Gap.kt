package com.honestfamily.dashboard.wear

enum class Gap(val why: String, val title: String, val fix: String, val need: String) {
    PHONE("폰과 끊김", "폰과 끊겼어요", "폰 블루투스나 와이파이를 켜\u00A0주세요", "폰 블루투스나 와이파이\u00A0필요"),
    APP("폰 앱 옛 버전", "폰 앱이 옛 버전이에요", "폰의 AI 대시보드 앱을 새로 깔아\u00A0주세요", "폰 앱을 새로 깔면 돼요"),
    INTERNET("인터넷 없음", "인터넷이 안 돼요", "폰 데이터나 와이파이를 켜\u00A0주세요", "폰 데이터나 와이파이\u00A0필요"),
}
