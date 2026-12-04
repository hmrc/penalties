/*
 * Copyright 2023 HM Revenue & Customs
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

import base.{LPPDetailsBase, LSPDetailsBase, LogCapturing, SpecBase}
import config.AppConfig
import connectors.parsers.getFinancialDetails.FinancialDetailsParser._
import models.getFinancialDetails.totalisation.{FinancialDetailsTotalisation, InterestTotalisation, RegimeTotalisation}
import models.getFinancialDetails.{DocumentDetails, FinancialDetails, LineItemDetails}
import models.getPenaltyDetails.appealInfo.{AppealInformationType, AppealLevelEnum}
import models.getPenaltyDetails.latePayment.PrincipalChargeMainTr.{ManualLPP, VATReturnCharge, VATReturnFirstLPP, VATReturnSecondLPP}
import models.getPenaltyDetails.latePayment._
import models.getPenaltyDetails.{GetPenaltyDetails, Totalisations}
import models.hipPenaltyDetails.appealInfo.AppealStatusEnum
import models.hipPenaltyDetails.latePayment.InformalStandoverDates
import models.{AgnosticEnrolmentKey, Id, IdType, Regime}
import org.mockito.ArgumentMatchers
import org.mockito.Mockito.{mock, reset, when}
import play.api.http.Status
import play.api.http.Status.INTERNAL_SERVER_ERROR
import play.api.test.Helpers._
import uk.gov.hmrc.http.HeaderCarrier
import services.PenaltiesFrontendService._

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}

class PenaltiesFrontendServiceSpec extends SpecBase with LogCapturing with LPPDetailsBase with LSPDetailsBase {
  implicit val ec: ExecutionContext                        = injector.instanceOf[ExecutionContext]
  implicit val hc: HeaderCarrier                           = HeaderCarrier()
  val mockAppConfig: AppConfig                             = mock(classOf[AppConfig])
  val mockFinancialDetailsService: FinancialDetailsService = mock(classOf[FinancialDetailsService])

  val manualLPP: LPPDetails = LPPDetails(
    penaltyCategory = LPPPenaltyCategoryEnum.ManualLPPenalty,
    penaltyChargeReference = None,
    principalChargeReference = "penalty123456",
    penaltyChargeCreationDate = Some(LocalDate.of(2023, 4, 1)),
    penaltyStatus = LPPPenaltyStatusEnum.Posted,
    penaltyAmountAccruing = 0,
    penaltyAmountPosted = BigDecimal(100),
    penaltyAmountOutstanding = Some(BigDecimal(45)),
    penaltyAmountPaid = Some(BigDecimal(55)),
    principalChargeMainTransaction = ManualLPP,
    principalChargeBillingFrom = LocalDate.of(2023, 4, 1),
    principalChargeBillingTo = LocalDate.of(2023, 4, 1),
    principalChargeDueDate = LocalDate.of(2023, 4, 1),
    accrualsPaused = None,
    chargeClassificationValue = None,
    parentFormalStandover = None,
    parentInformalStandover = None,
    penaltyInformalStandover = None,
    informalStandoverDates = None,
    ttpForParent = None,
    ttpStartDateForParent = None,
    ttpEndDateForParent = None,
    ttpForPenalty = None,
    ttpStartDateForPenalty = None,
    ttpEndDateForPenalty = None,
    LPP1LRDays = None,
    LPP1HRDays = None,
    LPP2Days = None,
    LPP1HRCalculationAmount = None,
    LPP1LRCalculationAmount = None,
    LPP2Percentage = None,
    LPP1LRPercentage = None,
    LPP1HRPercentage = None,
    communicationsDate = None,
    penaltyChargeDueDate = None,
    appealInformation =  None,
    principalChargeLatestClearing =  None,
    vatOutstandingAmount =  None,
    metadata = LPPDetailsMetadata(mainTransaction = Some(ManualLPP)),
    supplement = false
  )

  val getPenaltyDetails: GetPenaltyDetails = GetPenaltyDetails(
    totalisations = None,
    lateSubmissionPenalty = None,
    latePaymentPenalty = Some(
      LatePaymentPenalty(
        Some(
          Seq(
            lpp2.copy(penaltyStatus = LPPPenaltyStatusEnum.Posted, penaltyChargeReference = Some("123456790")),
            lpp1PrincipalChargeDueToday.copy(penaltyStatus = LPPPenaltyStatusEnum.Posted, penaltyChargeReference = Some("123456789"))
          )
        )
      )
    ),
    breathingSpace = None
  )

  class Setup {
    reset(mockAppConfig)
    reset(mockFinancialDetailsService)
    val sampleFinancialDetails: FinancialDetails = FinancialDetails(
      documentDetails = Some(
        Seq(
          DocumentDetails(
            chargeReferenceNumber = Some("1234567890"),
            documentOutstandingAmount = Some(123.45),
            lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnSecondLPP)))),
            documentTotalAmount = Some(100.00),
            issueDate = Some(LocalDate.now())
          ),
          DocumentDetails(
            chargeReferenceNumber = Some("123456789"),
            documentOutstandingAmount = Some(123.45),
            lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnFirstLPP)))),
            documentTotalAmount = Some(100.00),
            issueDate = Some(LocalDate.now())
          )
        )),
      totalisation = None
    )
    val penaltiesFrontendService: PenaltiesFrontendService =
      new PenaltiesFrontendService(mockFinancialDetailsService, mockAppConfig)
  }

  private val enrolmentKey = AgnosticEnrolmentKey(Regime("VATC"), IdType("VRN"), Id("123456789"))

  "combineAPIData" should {
    "combine the financial details totalisations - if totalisations already present" in new Setup {
      val penaltyDetails = GetPenaltyDetails(
        totalisations = Some(
          Totalisations(
            LSPTotalValue = Some(123.45),
            penalisedPrincipalTotal = Some(321.45),
            LPPPostedTotal = None,
            LPPEstimatedTotal = None,
            totalAccountOverdue = None,
            totalAccountPostedInterest = None,
            totalAccountAccruingInterest = None
          )
        ),
        lateSubmissionPenalty = None,
        latePaymentPenalty = None,
        breathingSpace = None
      )

      val financialDetailsWithClearedItems: FinancialDetails = FinancialDetails(
        documentDetails = None,
        totalisation = None
      )

      val financialDetailsWithoutClearedItems: FinancialDetails = FinancialDetails(
        totalisation = Some(
          FinancialDetailsTotalisation(
            regimeTotalisation = Some(RegimeTotalisation(totalAccountOverdue = Some(123.45))),
            interestTotalisations = Some(InterestTotalisation(totalAccountPostedInterest = Some(12.34), totalAccountAccruingInterest = Some(43.21)))
          )),
        documentDetails = None
      )

      val expectedResult: Totalisations = Totalisations(
        LSPTotalValue = Some(123.45),
        penalisedPrincipalTotal = Some(321.45),
        LPPPostedTotal = None,
        LPPEstimatedTotal = None,
        totalAccountOverdue = Some(123.45),
        totalAccountPostedInterest = Some(12.34),
        totalAccountAccruingInterest = Some(43.21)
      )

      val result = penaltiesFrontendService.combineAPIData(penaltyDetails, financialDetailsWithClearedItems, financialDetailsWithoutClearedItems)
      result.map(_.totalisations) shouldBe Right(Some(expectedResult))
    }

    "combine the financial details totalisations - if totalisations already present (updating LPPPostedAmount with manual LPP amount)" in new Setup {
      val penaltyDetails = GetPenaltyDetails(
        totalisations = Some(
          Totalisations(
            LSPTotalValue = Some(123.45),
            penalisedPrincipalTotal = Some(321.45),
            LPPPostedTotal = Some(100.45),
            LPPEstimatedTotal = None,
            totalAccountOverdue = None,
            totalAccountPostedInterest = None,
            totalAccountAccruingInterest = None
          )
        ),
        lateSubmissionPenalty = None,
        latePaymentPenalty = Some(LatePaymentPenalty(Some(Seq(manualLPP)))),
        breathingSpace = None
      )

      val financialDetailsWithClearedItems: FinancialDetails = FinancialDetails(
        documentDetails = None,
        totalisation = None
      )

      val financialDetailsWithoutClearedItems: FinancialDetails = FinancialDetails(
        totalisation = Some(
          FinancialDetailsTotalisation(
            regimeTotalisation = Some(RegimeTotalisation(totalAccountOverdue = Some(123.45))),
            interestTotalisations = Some(InterestTotalisation(totalAccountPostedInterest = Some(12.34), totalAccountAccruingInterest = Some(43.21)))
          )),
        documentDetails = None
      )

      val expectedResult: Totalisations = Totalisations(
        LSPTotalValue = Some(123.45),
        penalisedPrincipalTotal = Some(321.45),
        LPPPostedTotal = Some(145.45),
        LPPEstimatedTotal = None,
        totalAccountOverdue = Some(123.45),
        totalAccountPostedInterest = Some(12.34),
        totalAccountAccruingInterest = Some(43.21)
      )

      val result = penaltiesFrontendService.combineAPIData(penaltyDetails, financialDetailsWithClearedItems, financialDetailsWithoutClearedItems)
      result.map(_.totalisations) shouldBe Right(Some(expectedResult))
    }

    "combine the financial details totalisations - if totalisations NOT already present" in new Setup {
      val penaltyDetails = GetPenaltyDetails(
        totalisations = None,
        lateSubmissionPenalty = None,
        latePaymentPenalty = None,
        breathingSpace = None
      )

      val financialDetailsWithClearedItems: FinancialDetails = FinancialDetails(
        documentDetails = None,
        totalisation = None
      )

      val financialDetailsWithoutClearedItems: FinancialDetails = FinancialDetails(
        totalisation = Some(
          FinancialDetailsTotalisation(
            regimeTotalisation = Some(RegimeTotalisation(totalAccountOverdue = Some(123.45))),
            interestTotalisations = Some(InterestTotalisation(totalAccountPostedInterest = Some(12.34), totalAccountAccruingInterest = None))
          )),
        documentDetails = None
      )

      val expectedResult: Totalisations = Totalisations(
        LSPTotalValue = None,
        penalisedPrincipalTotal = None,
        LPPPostedTotal = None,
        LPPEstimatedTotal = None,
        totalAccountOverdue = Some(123.45),
        totalAccountPostedInterest = Some(12.34),
        totalAccountAccruingInterest = None
      )

      val result = penaltiesFrontendService.combineAPIData(penaltyDetails, financialDetailsWithClearedItems, financialDetailsWithoutClearedItems)
      result.map(_.totalisations) shouldBe Right(Some(expectedResult))
    }

    "combine the financial details totalisations - if totalisations NOT already present (inserting manual LPP amount)" in new Setup {
      val penaltyDetails = GetPenaltyDetails(
        totalisations = None,
        lateSubmissionPenalty = None,
        latePaymentPenalty = Some(LatePaymentPenalty(Some(Seq(manualLPP)))),
        breathingSpace = None
      )

      val financialDetailsWithClearedItems: FinancialDetails = FinancialDetails(
        documentDetails = None,
        totalisation = None
      )

      val financialDetailsWithoutClearedItems: FinancialDetails = FinancialDetails(
        totalisation = Some(
          FinancialDetailsTotalisation(
            regimeTotalisation = Some(RegimeTotalisation(totalAccountOverdue = Some(123.45))),
            interestTotalisations = Some(InterestTotalisation(totalAccountPostedInterest = Some(12.34), totalAccountAccruingInterest = None))
          )),
        documentDetails = None
      )

      val expectedResult: Totalisations = Totalisations(
        LSPTotalValue = None,
        penalisedPrincipalTotal = None,
        LPPPostedTotal = Some(45.00),
        LPPEstimatedTotal = None,
        totalAccountOverdue = Some(123.45),
        totalAccountPostedInterest = Some(12.34),
        totalAccountAccruingInterest = None
      )

      val result = penaltiesFrontendService.combineAPIData(penaltyDetails, financialDetailsWithClearedItems, financialDetailsWithoutClearedItems)
      result.map(_.totalisations) shouldBe Right(Some(expectedResult))
    }

    "construct a manual LPP from the 1811 data and insert a generated LPP entry into the API 1812 data" should {
      "append the new data" in new Setup {
        val penaltyDetailsWithFirstAndSecondPenalty = GetPenaltyDetails(
          totalisations = None,
          lateSubmissionPenalty = None,
          latePaymentPenalty = Some(
            LatePaymentPenalty(
              details = Some(
                Seq(
                  LPPDetails(
                    penaltyCategory = LPPPenaltyCategoryEnum.SecondPenalty,
                    principalChargeReference = "1234567890",
                    penaltyChargeReference = Some("1234567890"),
                    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                    appealInformation = Some(
                      Seq(AppealInformationType(
                        appealStatus = Some(AppealStatusEnum.Unappealable),
                        appealLevel = Some(AppealLevelEnum.HMRC),
                        appealDescription = Some("Some value")))),
                    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                    principalChargeDueDate = LocalDate.of(2022, 10, 30),
                    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyAmountOutstanding = None,
                    penaltyAmountPaid = None,
                    penaltyAmountPosted = 0,
                    LPP1LRDays = Some("15"),
                    LPP1HRDays = Some("31"),
                    LPP2Days = Some("31"),
                    LPP1HRCalculationAmount = Some(99.99),
                    LPP1LRCalculationAmount = Some(99.99),
                    LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                    LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                    principalChargeLatestClearing = None,
                    metadata = LPPDetailsMetadata(),
                    penaltyAmountAccruing = BigDecimal(99.9),
                    principalChargeMainTransaction = VATReturnCharge,
                    vatOutstandingAmount = Some(BigDecimal(123.45)),
                    supplement = false,
                    accrualsPaused = None,
                    chargeClassificationValue = None,
                    parentFormalStandover = None,
                    parentInformalStandover = None,
                    penaltyInformalStandover = None,
                    informalStandoverDates = None,
                    ttpForParent = None,
                    ttpStartDateForParent = None,
                    ttpEndDateForParent = None,
                    ttpForPenalty = None,
                    ttpStartDateForPenalty = None,
                    ttpEndDateForPenalty = None
                  ),
                  LPPDetails(
                    penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
                    principalChargeReference = "1234567890",
                    penaltyChargeReference = Some("1234567890"),
                    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                    appealInformation = Some(
                      Seq(AppealInformationType(
                        appealStatus = Some(AppealStatusEnum.Unappealable),
                        appealLevel = Some(AppealLevelEnum.HMRC),
                        appealDescription = Some("Some value")))),
                    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                    principalChargeDueDate = LocalDate.of(2022, 10, 30),
                    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyAmountOutstanding = None,
                    penaltyAmountPaid = None,
                    penaltyAmountPosted = 0,
                    LPP1LRDays = Some("15"),
                    LPP1HRDays = Some("31"),
                    LPP2Days = Some("31"),
                    LPP1HRCalculationAmount = Some(99.99),
                    LPP1LRCalculationAmount = Some(99.99),
                    LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                    LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                    principalChargeLatestClearing = None,
                    metadata = LPPDetailsMetadata(),
                    penaltyAmountAccruing = BigDecimal(99.9),
                    principalChargeMainTransaction = VATReturnCharge,
                    vatOutstandingAmount = Some(BigDecimal(123.45)),
                    supplement = false,
                    accrualsPaused = None,
                    chargeClassificationValue = None,
                    parentFormalStandover = None,
                    parentInformalStandover = None,
                    penaltyInformalStandover = None,
                    informalStandoverDates = None,
                    ttpForParent = None,
                    ttpStartDateForParent = None,
                    ttpEndDateForParent = None,
                    ttpForPenalty = None,
                    ttpStartDateForPenalty = None,
                    ttpEndDateForPenalty = None
                  )
                )
              )
            )),
          breathingSpace = None
        )

        val financialDetails: FinancialDetails = FinancialDetails(
          documentDetails = Some(
            Seq(
              DocumentDetails(
                chargeReferenceNumber = Some("1234567890"),
                documentOutstandingAmount = Some(123.45),
                lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnSecondLPP)))),
                documentTotalAmount = Some(100),
                issueDate = Some(LocalDate.of(2022, 1, 1))
              ),
              DocumentDetails(
                chargeReferenceNumber = Some("1234567890"),
                documentOutstandingAmount = Some(123.45),
                lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnFirstLPP)))),
                documentTotalAmount = Some(100),
                issueDate = Some(LocalDate.of(2022, 1, 1))
              ),
              DocumentDetails(
                chargeReferenceNumber = Some("penalty123456"),
                documentOutstandingAmount = Some(BigDecimal(45)),
                lineItemDetails = Some(Seq(LineItemDetails(Some(ManualLPP)))),
                documentTotalAmount = Some(BigDecimal(100)),
                issueDate = Some(LocalDate.of(2023, 4, 1))
              )
            )),
          totalisation = None
        )

        val expectedResult = LatePaymentPenalty(
          details = Some(
            Seq(
              LPPDetails(
                penaltyCategory = LPPPenaltyCategoryEnum.SecondPenalty,
                principalChargeReference = "1234567890",
                penaltyChargeReference = Some("1234567890"),
                penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                appealInformation = Some(
                  Seq(
                    AppealInformationType(
                      appealStatus = Some(AppealStatusEnum.Unappealable),
                      appealLevel = Some(AppealLevelEnum.HMRC),
                      appealDescription = Some("Some value")))),
                principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                principalChargeDueDate = LocalDate.of(2022, 10, 30),
                communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyAmountOutstanding = None,
                penaltyAmountPaid = None,
                penaltyAmountPosted = 0,
                LPP1LRDays = Some("15"),
                LPP1HRDays = Some("31"),
                LPP2Days = Some("31"),
                LPP1HRCalculationAmount = Some(99.99),
                LPP1LRCalculationAmount = Some(99.99),
                LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                principalChargeLatestClearing = None,
                metadata = LPPDetailsMetadata(
                  mainTransaction = Some(VATReturnCharge)
                ),
                penaltyAmountAccruing = BigDecimal(99.9),
                principalChargeMainTransaction = VATReturnCharge,
                vatOutstandingAmount = Some(BigDecimal(123.45)),
                supplement = false,
                accrualsPaused = None,
                chargeClassificationValue = None,
                parentFormalStandover = None,
                parentInformalStandover = None,
                penaltyInformalStandover = None,
                informalStandoverDates = None,
                ttpForParent = None,
                ttpStartDateForParent = None,
                ttpEndDateForParent = None,
                ttpForPenalty = None,
                ttpStartDateForPenalty = None,
                ttpEndDateForPenalty = None
              ),
              LPPDetails(
                penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
                principalChargeReference = "1234567890",
                penaltyChargeReference = Some("1234567890"),
                penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                appealInformation = Some(
                  Seq(
                    AppealInformationType(
                      appealStatus = Some(AppealStatusEnum.Unappealable),
                      appealLevel = Some(AppealLevelEnum.HMRC),
                      appealDescription = Some("Some value")))),
                principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                principalChargeDueDate = LocalDate.of(2022, 10, 30),
                communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyAmountOutstanding = None,
                penaltyAmountPaid = None,
                penaltyAmountPosted = 0,
                LPP1LRDays = Some("15"),
                LPP1HRDays = Some("31"),
                LPP2Days = Some("31"),
                LPP1HRCalculationAmount = Some(99.99),
                LPP1LRCalculationAmount = Some(99.99),
                LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                principalChargeLatestClearing = None,
                metadata = LPPDetailsMetadata(
                  mainTransaction = Some(VATReturnCharge)
                ),
                penaltyAmountAccruing = BigDecimal(99.9),
                principalChargeMainTransaction = VATReturnCharge,
                vatOutstandingAmount = Some(BigDecimal(123.45)),
                supplement = false,
                accrualsPaused = None,
                chargeClassificationValue = None,
                parentFormalStandover = None,
                parentInformalStandover = None,
                penaltyInformalStandover = None,
                informalStandoverDates = None,
                ttpForParent = None,
                ttpStartDateForParent = None,
                ttpEndDateForParent = None,
                ttpForPenalty = None,
                ttpStartDateForPenalty = None,
                ttpEndDateForPenalty = None
              ),
              manualLPP
            )
          )
        )

        val result = penaltiesFrontendService.combineAPIData(penaltyDetailsWithFirstAndSecondPenalty, financialDetails, FinancialDetails(None, None))
        result.map(_.latePaymentPenalty) shouldBe Right(Some(expectedResult))
      }

      "append the new data - defaulting the penaltyAmountOutstanding to documentTotalAmount when not present for penaltyAmountPaid" in new Setup {
        val penaltyDetailsWithFirstAndSecondPenalty = GetPenaltyDetails(
          totalisations = None,
          lateSubmissionPenalty = None,
          latePaymentPenalty = Some(
            LatePaymentPenalty(
              details = Some(
                Seq(
                  LPPDetails(
                    penaltyCategory = LPPPenaltyCategoryEnum.SecondPenalty,
                    principalChargeReference = "1234567890",
                    penaltyChargeReference = Some("1234567890"),
                    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                    appealInformation = Some(
                      Seq(AppealInformationType(
                        appealStatus = Some(AppealStatusEnum.Unappealable),
                        appealLevel = Some(AppealLevelEnum.HMRC),
                        appealDescription = Some("Some value")))),
                    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                    principalChargeDueDate = LocalDate.of(2022, 10, 30),
                    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyAmountOutstanding = None,
                    penaltyAmountPaid = None,
                    penaltyAmountPosted = 0,
                    LPP1LRDays = Some("15"),
                    LPP1HRDays = Some("31"),
                    LPP2Days = Some("31"),
                    LPP1HRCalculationAmount = Some(99.99),
                    LPP1LRCalculationAmount = Some(99.99),
                    LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                    LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                    principalChargeLatestClearing = None,
                    metadata = LPPDetailsMetadata(),
                    penaltyAmountAccruing = BigDecimal(99.9),
                    principalChargeMainTransaction = VATReturnCharge,
                    vatOutstandingAmount = Some(BigDecimal(123.45)),
                    supplement = false,
                    accrualsPaused = None,
                    chargeClassificationValue = None,
                    parentFormalStandover = None,
                    parentInformalStandover = None,
                    penaltyInformalStandover = None,
                    informalStandoverDates = None,
                    ttpForParent = None,
                    ttpStartDateForParent = None,
                    ttpEndDateForParent = None,
                    ttpForPenalty = None,
                    ttpStartDateForPenalty = None,
                    ttpEndDateForPenalty = None
                  ),
                  LPPDetails(
                    penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
                    principalChargeReference = "1234567890",
                    penaltyChargeReference = Some("1234567890"),
                    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                    appealInformation = Some(
                      Seq(AppealInformationType(
                        appealStatus = Some(AppealStatusEnum.Unappealable),
                        appealLevel = Some(AppealLevelEnum.HMRC),
                        appealDescription = Some("Some value")))),
                    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                    principalChargeDueDate = LocalDate.of(2022, 10, 30),
                    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                    penaltyAmountOutstanding = None,
                    penaltyAmountPaid = None,
                    penaltyAmountPosted = 0,
                    LPP1LRDays = Some("15"),
                    LPP1HRDays = Some("31"),
                    LPP2Days = Some("31"),
                    LPP1HRCalculationAmount = Some(99.99),
                    LPP1LRCalculationAmount = Some(99.99),
                    LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                    LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                    principalChargeLatestClearing = None,
                    metadata = LPPDetailsMetadata(),
                    penaltyAmountAccruing = BigDecimal(99.9),
                    principalChargeMainTransaction = VATReturnCharge,
                    vatOutstandingAmount = Some(BigDecimal(123.45)),
                    supplement = false,
                    accrualsPaused = None,
                    chargeClassificationValue = None,
                    parentFormalStandover = None,
                    parentInformalStandover = None,
                    penaltyInformalStandover = None,
                    informalStandoverDates = None,
                    ttpForParent = None,
                    ttpStartDateForParent = None,
                    ttpEndDateForParent = None,
                    ttpForPenalty = None,
                    ttpStartDateForPenalty = None,
                    ttpEndDateForPenalty = None
                  )
                )
              )
            )),
          breathingSpace = None
        )

        val financialDetails: FinancialDetails = FinancialDetails(
          documentDetails = Some(
            Seq(
              DocumentDetails(
                chargeReferenceNumber = Some("1234567890"),
                documentOutstandingAmount = Some(123.45),
                lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnSecondLPP)))),
                documentTotalAmount = Some(100),
                issueDate = Some(LocalDate.of(2022, 1, 1))
              ),
              DocumentDetails(
                chargeReferenceNumber = Some("1234567890"),
                documentOutstandingAmount = Some(123.45),
                lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnFirstLPP)))),
                documentTotalAmount = Some(100),
                issueDate = Some(LocalDate.of(2022, 1, 1))
              ),
              DocumentDetails(
                chargeReferenceNumber = Some("penalty123456"),
                documentOutstandingAmount = Some(BigDecimal(100)),
                lineItemDetails = Some(Seq(LineItemDetails(Some(ManualLPP)))),
                documentTotalAmount = Some(BigDecimal(100)),
                issueDate = Some(LocalDate.of(2023, 4, 1))
              )
            )),
          totalisation = None
        )

        val expectedResult = LatePaymentPenalty(
          details = Some(
            Seq(
              LPPDetails(
                penaltyCategory = LPPPenaltyCategoryEnum.SecondPenalty,
                principalChargeReference = "1234567890",
                penaltyChargeReference = Some("1234567890"),
                penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                appealInformation = Some(
                  Seq(
                    AppealInformationType(
                      appealStatus = Some(AppealStatusEnum.Unappealable),
                      appealLevel = Some(AppealLevelEnum.HMRC),
                      appealDescription = Some("Some value")))),
                principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                principalChargeDueDate = LocalDate.of(2022, 10, 30),
                communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyAmountOutstanding = None,
                penaltyAmountPaid = None,
                penaltyAmountPosted = 0,
                LPP1LRDays = Some("15"),
                LPP1HRDays = Some("31"),
                LPP2Days = Some("31"),
                LPP1HRCalculationAmount = Some(99.99),
                LPP1LRCalculationAmount = Some(99.99),
                LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                principalChargeLatestClearing = None,
                metadata = LPPDetailsMetadata(
                  mainTransaction = Some(VATReturnCharge)
                ),
                penaltyAmountAccruing = BigDecimal(99.9),
                principalChargeMainTransaction = VATReturnCharge,
                vatOutstandingAmount = Some(BigDecimal(123.45)),
                supplement = false,
                accrualsPaused = None,
                chargeClassificationValue = None,
                parentFormalStandover = None,
                parentInformalStandover = None,
                penaltyInformalStandover = None,
                informalStandoverDates = None,
                ttpForParent = None,
                ttpStartDateForParent = None,
                ttpEndDateForParent = None,
                ttpForPenalty = None,
                ttpStartDateForPenalty = None,
                ttpEndDateForPenalty = None
              ),
              LPPDetails(
                penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
                principalChargeReference = "1234567890",
                penaltyChargeReference = Some("1234567890"),
                penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                appealInformation = Some(
                  Seq(
                    AppealInformationType(
                      appealStatus = Some(AppealStatusEnum.Unappealable),
                      appealLevel = Some(AppealLevelEnum.HMRC),
                      appealDescription = Some("Some value")))),
                principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                principalChargeDueDate = LocalDate.of(2022, 10, 30),
                communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                penaltyAmountOutstanding = None,
                penaltyAmountPaid = None,
                penaltyAmountPosted = 0,
                LPP1LRDays = Some("15"),
                LPP1HRDays = Some("31"),
                LPP2Days = Some("31"),
                LPP1HRCalculationAmount = Some(99.99),
                LPP1LRCalculationAmount = Some(99.99),
                LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                principalChargeLatestClearing = None,
                metadata = LPPDetailsMetadata(
                  mainTransaction = Some(VATReturnCharge)
                ),
                penaltyAmountAccruing = BigDecimal(99.9),
                principalChargeMainTransaction = VATReturnCharge,
                vatOutstandingAmount = Some(BigDecimal(123.45)),
                supplement = false,
                accrualsPaused = None,
                chargeClassificationValue = None,
                parentFormalStandover = None,
                parentInformalStandover = None,
                penaltyInformalStandover = None,
                informalStandoverDates = None,
                ttpForParent = None,
                ttpStartDateForParent = None,
                ttpEndDateForParent = None,
                ttpForPenalty = None,
                ttpStartDateForPenalty = None,
                ttpEndDateForPenalty = None
              ),
              manualLPP.copy(penaltyAmountPaid = Some(0), penaltyAmountOutstanding = Some(BigDecimal(100)))
            )
          )
        )

        val result = penaltiesFrontendService.combineAPIData(penaltyDetailsWithFirstAndSecondPenalty, financialDetails, FinancialDetails(None, None))
        result.map(_.latePaymentPenalty) shouldBe Right(Some(expectedResult))
      }

      "return a typed error when a manual LPP document is missing a required field" in new Setup {
        val financialDetails: FinancialDetails = FinancialDetails(
          documentDetails = Some(
            Seq(
              DocumentDetails(
                chargeReferenceNumber = Some("penalty123456"),
                documentOutstandingAmount = Some(BigDecimal(45)),
                lineItemDetails = Some(Seq(LineItemDetails(Some(ManualLPP)))),
                documentTotalAmount = None,
                issueDate = Some(LocalDate.of(2023, 4, 1))
              )
            )),
          totalisation = None
        )

        val result = penaltiesFrontendService.combineAPIData(getPenaltyDetails, financialDetails, FinancialDetails(None, None))
        result shouldBe Left(MissingManualLPPField("documentTotalAmount"))
      }
    }

    "combined the financial details when there is no outstanding amount (there is no vatOutstandingAmount)" in new Setup {
      val penaltyDetailsWithFirstPenalty: GetPenaltyDetails = GetPenaltyDetails(
        totalisations = None,
        lateSubmissionPenalty = None,
        latePaymentPenalty = Some(
          LatePaymentPenalty(
            details = Some(
              Seq(
                LPPDetails(
                  penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
                  principalChargeReference = "1234567890",
                  penaltyChargeReference = Some("1234567890"),
                  penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
                  penaltyStatus = LPPPenaltyStatusEnum.Accruing,
                  appealInformation = Some(
                    Seq(
                      AppealInformationType(
                        appealStatus = Some(AppealStatusEnum.Unappealable),
                        appealLevel = Some(AppealLevelEnum.HMRC),
                        appealDescription = Some("Some value")))),
                  principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
                  principalChargeBillingTo = LocalDate.of(2022, 10, 30),
                  principalChargeDueDate = LocalDate.of(2022, 10, 30),
                  communicationsDate = Some(LocalDate.of(2022, 10, 30)),
                  penaltyAmountOutstanding = None,
                  penaltyAmountPaid = None,
                  penaltyAmountPosted = 0,
                  LPP1LRDays = Some("15"),
                  LPP1HRDays = Some("31"),
                  LPP2Days = Some("31"),
                  LPP1HRCalculationAmount = Some(99.99),
                  LPP1LRCalculationAmount = Some(99.99),
                  LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
                  LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
                  LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
                  penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
                  principalChargeLatestClearing = None,
                  metadata = LPPDetailsMetadata(),
                  penaltyAmountAccruing = BigDecimal(99.9),
                  principalChargeMainTransaction = VATReturnCharge,
                  vatOutstandingAmount = None,
                  supplement = false,
                  accrualsPaused = Some(true),
                  chargeClassificationValue = Some("0"),
                  parentFormalStandover = Some(144.21),
                  parentInformalStandover = Some(144.21),
                  penaltyInformalStandover = Some(144.21),
                  informalStandoverDates = Some(Seq(InformalStandoverDates(
                    informalStandoverStartDate = Some(LocalDate.of(2022, 10, 30)),
                    informalStandoverEndDate = Some(LocalDate.of(2022, 10, 30))
                  ))),
                  ttpForParent = Some(true),
                  ttpStartDateForParent = Some(LocalDate.of(2022, 10, 30)),
                  ttpEndDateForParent = Some(LocalDate.of(2022, 10, 30)),
                  ttpForPenalty = Some(true),
                  ttpStartDateForPenalty = Some(LocalDate.of(2022, 10, 30)),
                  ttpEndDateForPenalty = Some(LocalDate.of(2022, 10, 30))
                )
              )
            )
          )),
        breathingSpace = None
      )

      val financialDetails: FinancialDetails = FinancialDetails(
        documentDetails = Some(
          Seq(
            DocumentDetails(
              chargeReferenceNumber = Some("1234567890"),
              documentOutstandingAmount = None,
              lineItemDetails = Some(Seq(LineItemDetails(Some(VATReturnFirstLPP)))),
              documentTotalAmount = Some(100.00),
              issueDate = Some(LocalDate.now())
            )
          )),
        totalisation = None
      )

      val expectedResult: LatePaymentPenalty = LatePaymentPenalty(
        details = Some(
          Seq(
            LPPDetails(
              penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
              principalChargeReference = "1234567890",
              penaltyChargeReference = Some("1234567890"),
              penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
              penaltyStatus = LPPPenaltyStatusEnum.Accruing,
              appealInformation = Some(
                Seq(
                  AppealInformationType(
                    appealStatus = Some(AppealStatusEnum.Unappealable),
                    appealLevel = Some(AppealLevelEnum.HMRC),
                    appealDescription = Some("Some value")))),
              principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
              principalChargeBillingTo = LocalDate.of(2022, 10, 30),
              principalChargeDueDate = LocalDate.of(2022, 10, 30),
              communicationsDate = Some(LocalDate.of(2022, 10, 30)),
              penaltyAmountOutstanding = None,
              penaltyAmountPaid = None,
              penaltyAmountPosted = 0,
              LPP1LRDays = Some("15"),
              LPP1HRDays = Some("31"),
              LPP2Days = Some("31"),
              LPP1HRCalculationAmount = Some(99.99),
              LPP1LRCalculationAmount = Some(99.99),
              LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
              LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
              LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
              penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
              principalChargeLatestClearing = None,
              metadata = LPPDetailsMetadata(
                mainTransaction = Some(VATReturnCharge)
              ),
              penaltyAmountAccruing = BigDecimal(99.9),
              principalChargeMainTransaction = VATReturnCharge,
              vatOutstandingAmount = None,
              supplement = false,
              accrualsPaused = Some(true),
              chargeClassificationValue = Some("0"),
              parentFormalStandover = Some(144.21),
              parentInformalStandover = Some(144.21),
              penaltyInformalStandover = Some(144.21),
              informalStandoverDates = Some(Seq(InformalStandoverDates(
                informalStandoverStartDate = Some(LocalDate.of(2022, 10, 30)),
                informalStandoverEndDate = Some(LocalDate.of(2022, 10, 30))
              ))),
              ttpForParent = Some(true),
              ttpStartDateForParent = Some(LocalDate.of(2022, 10, 30)),
              ttpEndDateForParent = Some(LocalDate.of(2022, 10, 30)),
              ttpForPenalty = Some(true),
              ttpStartDateForPenalty = Some(LocalDate.of(2022, 10, 30)),
              ttpEndDateForPenalty = Some(LocalDate.of(2022, 10, 30))
            )
          )
        )
      )

      val result =
        penaltiesFrontendService.combineAPIData(penaltyDetailsWithFirstPenalty, financialDetails, FinancialDetails(None, None))
      result.map(_.latePaymentPenalty) shouldBe Right(Some(expectedResult))
    }
  }

  "handleAndCombineGetFinancialDetailsData" should {

    s"return a typed error when the first API 1811 call fails" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(Future.successful(Left(FinancialDetailsFailureResponse(INTERNAL_SERVER_ERROR))))
      val result =
        penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsUnexpectedStatus(INTERNAL_SERVER_ERROR, clearedItemsCallSucceeded = false))
    }

    "return a typed error when the first API 1811 call response body is malformed" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(Future.successful(Left(FinancialDetailsMalformed)))
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsMalformedResponse(enrolmentKey, clearedItemsCallSucceeded = false))
    }

    "return a typed error when the first API 1811 call returns 404" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(Future.successful(Left(FinancialDetailsFailureResponse(Status.NOT_FOUND))))
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsNotFound(enrolmentKey, clearedItemsCallSucceeded = false))
    }

    "return no penalty details when the first API 1811 call returns no data and penalty data contains LPPs" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(Future.successful(Left(FinancialDetailsNoContent)))
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Right(NoPenaltyDetailsFromFirstNoContent)
    }

    "return a typed error when the second API 1811 call fails" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any())).thenReturn(
        Future.successful(Right(FinancialDetailsSuccessResponse(sampleFinancialDetails))),
        Future.successful(Left(FinancialDetailsFailureResponse(INTERNAL_SERVER_ERROR)))
      )
      val result =
        penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsUnexpectedStatus(INTERNAL_SERVER_ERROR, clearedItemsCallSucceeded = true))
    }

    "return a typed error when the second API 1811 call response body is malformed" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any())).thenReturn(
        Future.successful(Right(FinancialDetailsSuccessResponse(sampleFinancialDetails))),
        Future.successful(Left(FinancialDetailsMalformed))
      )
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsMalformedResponse(enrolmentKey, clearedItemsCallSucceeded = true))
    }

    "return a typed error when the second API 1811 call returns 404" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any())).thenReturn(
        Future.successful(Right(FinancialDetailsSuccessResponse(sampleFinancialDetails))),
        Future.successful(Left(FinancialDetailsFailureResponse(Status.NOT_FOUND)))
      )
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Left(FinancialDetailsNotFound(enrolmentKey, clearedItemsCallSucceeded = true))
    }

    "return combined penalty details when the second API 1811 call returns no data" in new Setup {
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(
          Future.successful(Right(FinancialDetailsSuccessResponse(sampleFinancialDetails))),
          Future.successful(Left(FinancialDetailsNoContent))
        )
      val result = penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(getPenaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result).map(_.isInstanceOf[PenaltyDetailsFromSecondNoContent]) shouldBe Right(true)
    }

    "return unchanged penalty details when the first 1811 call returns no data and penalty data contains no LPPs" in new Setup {
      val penaltyDetails: GetPenaltyDetails = getPenaltyDetails.copy(latePaymentPenalty = None)
      when(mockFinancialDetailsService.getFinancialDetails(ArgumentMatchers.any(), ArgumentMatchers.any())(ArgumentMatchers.any()))
        .thenReturn(Future.successful(Left(FinancialDetailsNoContent)))
      val result =
        penaltiesFrontendService.handleAndCombineGetFinancialDetailsData(penaltyDetails, enrolmentKey)(implicitly, implicitly)
      await(result) shouldBe Right(PenaltyDetailsFromFirstNoContent(penaltyDetails))
    }
  }

}
