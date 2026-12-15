package com.ahn.presentation.ui.screen.setting

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.net.URI

class AppRecommendationTest :
    BehaviorSpec({

        isolationMode = IsolationMode.InstancePerRoot

        Given("친구에게 추천하기 링크는") {
            val uri = URI(APP_SHARE_URL)

            Then("받는 사람의 기기에 맞는 스토어로 보내는 안내 페이지를 가리켜야 한다") {
                "${uri.scheme}://${uri.host}${uri.path}" shouldBe "https://deokwooahn.github.io/CalcMoney/app/"
            }

            Then("공유 유입을 구분하는 UTM을 붙여야 한다") {
                uri.query shouldBe "utm_source=app_share"
            }
        }
    })
