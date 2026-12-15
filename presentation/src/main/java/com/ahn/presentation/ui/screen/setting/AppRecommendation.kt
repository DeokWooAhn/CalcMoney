package com.ahn.presentation.ui.screen.setting

import android.content.Context
import android.content.Intent
import com.ahn.presentation.R

/**
 * 설정의 "친구에게 추천하기"가 공유하는 링크입니다. iOS `AppShareLink`와 같은 주소입니다.
 *
 * 받는 사람의 기기를 보고 App Store나 Play 스토어로 보내는 안내 페이지(`docs/app/index.html`)입니다.
 * 받는 사람이 아이폰을 써도 설치할 수 있게 Play 링크를 직접 보내지 않습니다(`docs/decisions/app-share-link.md`).
 * 페이지가 `utm_source`를 Play 설치 referrer로 넘겨, Play Console 획득 보고서와 Firebase 첫 실행 캠페인에서 공유 유입을 구분합니다.
 */
internal const val APP_SHARE_URL = "https://deokwooahn.github.io/CalcMoney/app/?utm_source=app_share"

/** 시스템 공유 시트로 앱 추천 메시지를 보냅니다. */
internal fun Context.shareAppRecommendation() {
    val sheetTitle = getString(R.string.share_app_sheet_title)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, getString(R.string.share_app_message, APP_SHARE_URL))
        // 공유 시트 상단 미리보기 제목. 받는 앱으로 가는 메시지(EXTRA_TEXT)에는 들어가지 않는다.
        putExtra(Intent.EXTRA_TITLE, sheetTitle)
    }

    startActivity(Intent.createChooser(sendIntent, sheetTitle))
}
