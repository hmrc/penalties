/*
 * Copyright 2024 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package services

import base.{LPPDetailsBase, LogCapturing, SpecBase}
import config.AppConfig
import config.featureSwitches.FeatureSwitching
import connectors.getPenaltyDetails.HIPPenaltyDetailsConnector
import connectors.parsers.getPenaltyDetails.HIPPenaltyDetailsParser._
import connectors.parsers.getPenaltyDetails.PenaltyDetailsParser.{
  GetPenaltyDetailsFailureResponse,
  GetPenaltyDetailsMalformed,
  GetPenaltyDetailsNoContent,
  GetPenaltyDetailsResponse,
  GetPenaltyDetailsSuccessResponse
}
import models.getPenaltyDetails.latePayment.PrincipalChargeMainTr.VATReturnCharge
import models.{AgnosticEnrolmentKey, Id, IdType, Regime}
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{mock, reset, when}
import play.api.Configuration
import play.api.http.Status.INTERNAL_SERVER_ERROR
import play.api.test.Helpers.{IM_A_TEAPOT, await, defaultAwaitTimeout}
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig
import utils.Logger.logger

import java.time.{Instant, LocalDate}
import scala.concurrent.{ExecutionContext, Future}

class PenaltyDetailsServiceSpec extends SpecBase with LogCapturing with LPPDetailsBase {
  implicit val ec: ExecutionContext                              = ExecutionContext.Implicits.global
  implicit val hc: HeaderCarrier                                 = HeaderCarrier()
  val mockHIPPenaltyDetailsConnector: HIPPenaltyDetailsConnector = mock(classOf[HIPPenaltyDetailsConnector])
  val vrn123456789: AgnosticEnrolmentKey = AgnosticEnrolmentKey(
    Regime("VATC"),
    IdType("VAT"),
    Id("123456789")
  )

  class Setup extends FeatureSwitching {
    val mockConfig: Configuration               = mock(classOf[Configuration])
    val mockServicesConfig: ServicesConfig      = mock(classOf[ServicesConfig])
    val filterService: FilterService            = injector.instanceOf(classOf[FilterService])
    override implicit val config: Configuration = mockConfig

    sys.props -= TIME_MACHINE_NOW
    sys.props -= ESTIMATED_LPP1_FILTER_END_DATE

    val mockAppConfig: AppConfig = new AppConfig(mockConfig, mockServicesConfig)
    val service                  = new PenaltyDetailsService(mockHIPPenaltyDetailsConnector, filterService)

    reset(mockHIPPenaltyDetailsConnector)
    reset(mockConfig)
    reset(mockServicesConfig)
  }

  "getPenaltyDetails" should {
    "call the HIP connector when CallAPI1812HIP feature switch is enabled" in new Setup {

      val mockHIPPenaltyDetailsResponseAsModel: models.hipPenaltyDetails.PenaltyDetails = models.hipPenaltyDetails.PenaltyDetails(
        processingDate = Instant.now(),
        totalisations = Some(
          models.hipPenaltyDetails.Totalisations(
            lspTotalValue = Some(200),
            penalisedPrincipalTotal = Some(2000),
            lppPostedTotal = Some(165.25),
            lppEstimatedTotal = Some(15.26),
            totalAccountOverdue = None,
            totalAccountPostedInterest = None,
            totalAccountAccruingInterest = None
          )
        ),
        lateSubmissionPenalty = Some(
          models.hipPenaltyDetails.lateSubmission.LateSubmissionPenalty(
            summary = models.hipPenaltyDetails.lateSubmission.LSPSummary(
              activePenaltyPoints = 10,
              inactivePenaltyPoints = 12,
              regimeThreshold = 10,
              penaltyChargeAmount = 684.25,
              lppInformalStandover = Some(true),
              pocAchievementDate = Some(LocalDate.of(2022, 1, 1))
            ),
            details = Seq(
              models.hipPenaltyDetails.lateSubmission.LSPDetails(
                penaltyNumber = "12345678901234",
                penaltyOrder = Some("01"),
                penaltyCategory = Some(models.hipPenaltyDetails.lateSubmission.LSPPenaltyCategoryEnum.Point),
                penaltyStatus = models.hipPenaltyDetails.lateSubmission.LSPPenaltyStatusEnum.Active,
                penaltyCreationDate = LocalDate.of(2022, 10, 30),
                penaltyExpiryDate = LocalDate.of(2022, 10, 30),
                communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                fapIndicator = Some("X"),
                lateSubmissions = Some(
                  Seq(
                    models.hipPenaltyDetails.lateSubmission.LateSubmission(
                      lateSubmissionID = "001",
                      incomeSource = Some("IT"),
                      taxPeriod = Some("23AA"),
                      taxPeriodStartDate = Some(LocalDate.of(2022, 1, 1)),
                      taxPeriodEndDate = Some(LocalDate.of(2022, 12, 31)),
                      taxPeriodDueDate = Some(LocalDate.of(2023, 2, 7)),
                      returnReceiptDate = Some(LocalDate.of(2023, 2, 1)),
                      taxReturnStatus = Some(models.hipPenaltyDetails.lateSubmission.TaxReturnStatusEnum.Fulfilled)
                    )
                  )
                ),
                expiryReason = Some(models.hipPenaltyDetails.lateSubmission.ExpiryReasonEnum.Adjustment),
                appealInformation = Some(
                  Seq(
                    models.hipPenaltyDetails.appealInfo.AppealInformationType(
                      appealStatus = Some(models.hipPenaltyDetails.appealInfo.AppealStatusEnum.Unappealable),
                      appealLevel = Some(models.hipPenaltyDetails.appealInfo.AppealLevelEnum.HMRC),
                      appealDescription = Some("Some value")
                    )
                  )
                ),
                chargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                chargeOutstandingAmount = Some(200),
                chargeAmount = Some(200),
                triggeringProcess = None,
                chargeReference = None
              )
            )
          )
        ),
        latePaymentPenalty = Some(
          models.hipPenaltyDetails.latePayment.LatePaymentPenalty(
            lppDetails = Some(
              Seq(
                models.hipPenaltyDetails.latePayment.LPPDetails(
                  principalChargeReference = "1234567890",
                  penaltyCategory = models.hipPenaltyDetails.latePayment.LPPPenaltyCategoryEnum.FirstPenalty,
                  penaltyStatus = Some(models.hipPenaltyDetails.latePayment.LPPPenaltyStatusEnum.Accruing),
                  penaltyAmountAccruing = BigDecimal(144.21),
                  penaltyAmountPosted = 0,
                  penaltyAmountPaid = None,
                  penaltyAmountOutstanding = None,
                  lpp1LRCalculationAmt = Some(99.99),
                  lpp1LRDays = Some("15"),
                  lpp1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                  lpp1HRCalculationAmt = Some(99.99),
                  lpp1HRDays = Some("31"),
                  lpp1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                  lpp2Days = Some("31"),
                  lpp2Percentage = Some(BigDecimal(4.00).setScale(2)),
                  penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                  communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                  penaltyChargeReference = Some("123456789"),
                  penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                  appealInformation = Some(Seq(models.hipPenaltyDetails.appealInfo.AppealInformationType(
                    appealStatus = Some(models.hipPenaltyDetails.appealInfo.AppealStatusEnum.Unappealable),
                    appealLevel = Some(models.hipPenaltyDetails.appealInfo.AppealLevelEnum.HMRC),
                    appealDescription = Some("Some value")
                  ))),
                  principalChargeDocNumber = Some("DOC1"),
                  principalChargeMainTr = VATReturnCharge,
                  principalChargeSubTr = Some("SUB1"),
                  principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                  principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                  principalChargeDueDate = LocalDate.of(2022, 10, 30),
                  principalChargeLatestClearing = None,
                  timeToPay = None,
                  supplement = false,
                  accrualsPaused = None,
                  chargeClassificationValue = None,
                  parentInformalStandover = None,
                  lppInformalStandover = None,
                  ttpForParent = None,
                  ttpStartDateForParent = None,
                  ttpEndDateForParent = None,
                  ttpForPenalty = None,
                  ttpStartDateForPenalty = None,
                  ttpEndDateForPenalty = None
                )
              )
            ),
            manualLPPIndicator = true
          )),
        breathingSpace = Some(
          Seq(
            models.hipPenaltyDetails.breathingSpace.BreathingSpace(bsStartDate = LocalDate.of(2023, 1, 1), bsEndDate = LocalDate.of(2023, 12, 31))
          ))
      )

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.successful(Right(HIPPenaltyDetailsSuccessResponse(mockHIPPenaltyDetailsResponseAsModel))))

      val result: GetPenaltyDetailsResponse = await(service.getPenaltyDetails(vrn123456789))

      result.isRight shouldBe true
      result.toOption.get.isInstanceOf[GetPenaltyDetailsSuccessResponse] shouldBe true

    }

    s"return $HIPPenaltyDetailsMalformed when the regular connector response body is malformed" in new Setup {
      

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.successful(Left(HIPPenaltyDetailsMalformed)))

      withCaptureOfLoggingFrom(logger) { logs =>
        val result: GetPenaltyDetailsResponse = await(service.getPenaltyDetails(vrn123456789))
        result.isLeft shouldBe true
        result.left.getOrElse(GetPenaltyDetailsFailureResponse(INTERNAL_SERVER_ERROR)) shouldBe GetPenaltyDetailsMalformed
        logs.map(_.getMessage) should contain(
          "[PenaltyDetailsService][getPenaltyDetails][VATC] - Failed to parse HTTP response into HIP model for VATC~VAT~123456789")
      }
    }

    s"return $HIPPenaltyDetailsNoContent when the regular connector response contains NO_DATA_FOUND" in new Setup {
      

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.successful(Left(HIPPenaltyDetailsNoContent)))

      withCaptureOfLoggingFrom(logger) { logs =>
        val result: GetPenaltyDetailsResponse = await(service.getPenaltyDetails(vrn123456789))
        result.isLeft shouldBe true
        result.left.getOrElse(GetPenaltyDetailsFailureResponse(INTERNAL_SERVER_ERROR)) shouldBe GetPenaltyDetailsNoContent
        logs.map(_.getMessage) should contain(
          "[PenaltyDetailsService][getPenaltyDetails][VATC] - No data was found for GetPenaltyDetails call")
      }
    }

    s"return $HIPPenaltyDetailsFailureResponse when the regular connector receives an unmatched status code" in new Setup {
      

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.successful(Left(HIPPenaltyDetailsFailureResponse(IM_A_TEAPOT))))

      withCaptureOfLoggingFrom(logger) { logs =>
        val result: GetPenaltyDetailsResponse = await(service.getPenaltyDetails(vrn123456789))
        result.isLeft shouldBe true
        result.left.getOrElse(GetPenaltyDetailsFailureResponse(INTERNAL_SERVER_ERROR)) shouldBe GetPenaltyDetailsFailureResponse(IM_A_TEAPOT)
        logs.map(_.getMessage) should contain(
          "[PenaltyDetailsService][getPenaltyDetails][VATC] - Unknown status returned from HIP connector for VATC~VAT~123456789")
      }
    }

    "throw an exception when the regular connector fails with an exception" in new Setup {
      

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.failed(new Exception("Something has gone wrong.")))

      val result: Exception = intercept[Exception](await(service.getPenaltyDetails(vrn123456789)))
      result.getMessage shouldBe "Something has gone wrong."
    }

    "handle HIP connector failures and convert to regular response format" in new Setup {
      

      import connectors.parsers.getPenaltyDetails.HIPPenaltyDetailsParser._

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.successful(Left(HIPPenaltyDetailsMalformed)))

      withCaptureOfLoggingFrom(logger) { logs =>
        val result: GetPenaltyDetailsResponse = await(service.getPenaltyDetails(vrn123456789))
        result.isLeft shouldBe true
        result.left.getOrElse(GetPenaltyDetailsFailureResponse(INTERNAL_SERVER_ERROR)) shouldBe GetPenaltyDetailsMalformed
        logs.map(_.getMessage) should contain(
          "[PenaltyDetailsService][getPenaltyDetails][VATC] - Failed to parse HTTP response into HIP model for VATC~VAT~123456789")
      }

      
    }

    "throw an exception when the HIP connector fails with an exception" in new Setup {
      

      when(mockHIPPenaltyDetailsConnector.getPenaltyDetails(ArgumentMatchers.eq(vrn123456789))(any()))
        .thenReturn(Future.failed(new Exception("Something has gone wrong with HIP.")))

      val result: Exception = intercept[Exception](await(service.getPenaltyDetails(vrn123456789)))
      result.getMessage shouldBe "Something has gone wrong with HIP."

      
    }
  }

}
