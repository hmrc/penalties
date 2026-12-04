/*
 * Copyright 2025 HM Revenue & Customs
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

package models.getPenaltyDetails.latePayment

import base.SpecBase
import models.getPenaltyDetails.appealInfo.{AppealInformationType, AppealLevelEnum}
import models.getPenaltyDetails.latePayment.PrincipalChargeMainTr.VATReturnCharge
import models.getPenaltyDetails.latePayment.{LPPDetails => NonHipLppDetails}
import models.hipPenaltyDetails.appealInfo.AppealStatusEnum
import models.hipPenaltyDetails.latePayment.{InformalStandoverDates, TimeToPay, LPPDetails => HipLppDetails}
import models.{getPenaltyDetails, hipPenaltyDetails}
import play.api.libs.json.{JsResult, JsValue, Json}

import java.time.LocalDate

class LPPDetailsSpec extends SpecBase {

  private val fullHipJson: JsValue = Json.parse(
    """
      |{
      |   "principalChargeReference": "1234567890",
      |   "penaltyCategory": "LPP1",
      |   "penaltyStatus": "P",
      |   "penaltyAmountAccruing": 1101.44,
      |   "penaltyAmountPosted": 1101.44,
      |   "penaltyAmountPaid": 1001.45,
      |   "penaltyAmountOutstanding": 99.99,
      |   "lpp1LRCalculationAmt": 144.21,
      |   "lpp1LRDays": "15",
      |   "lpp1LRPercentage": 2.00,
      |   "lpp1HRCalculationAmt": 144.21,
      |   "lpp1HRDays": "31",
      |   "lpp1HRPercentage": 2.00,
      |   "lpp2Days": "31",
      |   "lpp2Percentage": 4.00,
      |   "penaltyChargeCreationDate": "2022-10-30",
      |   "communicationsDate": "2022-10-30",
      |   "penaltyChargeReference": "12345678901234",
      |   "penaltyChargeDueDate": "2022-10-30",
      |   "appealInformation": [
      |     {
      |       "appealStatus": "99",
      |       "appealLevel": "01",
      |       "appealDescription": "Some value"
      |     }
      |   ],
      |   "principalChargeDocNumber": "DOC1",
      |   "principalChargeMainTr": "4700",
      |   "principalChargeSubTr": "SUB1",
      |   "principalChargeBillingFrom": "2022-10-30",
      |   "principalChargeBillingTo": "2022-10-30",
      |   "principalChargeDueDate": "2022-10-30",
      |   "principalChargeLatestClearing": "2022-10-30",
      |   "timeToPay": [
      |     {
      |       "ttpStartDate": "2022-10-30",
      |       "ttpEndDate": "2022-10-30",
      |       "ttpProposalDate": "2022-10-30",
      |       "ttpAgreementDate": "2022-10-30"
      |     }
      |   ],
      |   "supplement": true,
      |   "accrualsPaused": true,
      |   "chargeClassificationValue": "0",
      |   "parentFormalStandover": 144.21,
      |   "parentInformalStandover": 144.21,
      |   "penaltyInformalStandover": 144.21,
      |   "informalStandoverDates": [
      |     {
      |       "informalStandoverStartDate": "2022-10-30",
      |       "informalStandoverEndDate": "2022-10-30"
      |     }
      |   ],
      |   "ttpForParent": true,
      |   "ttpStartDateForParent": "2022-10-30",
      |   "ttpEndDateForParent": "2022-10-30",
      |   "ttpForPenalty": true,
      |   "ttpStartDateForPenalty": "2022-10-30",
      |   "ttpEndDateForPenalty": "2022-10-30"
      |}
      |""".stripMargin
  )

  private val hipJsonWithMissingOptionalFields: JsValue = Json.parse(
    """
      |{
      |   "principalChargeReference": "1234567890",
      |   "penaltyCategory": "LPP1",
      |   "penaltyAmountAccruing": 1101.44,
      |   "penaltyAmountPosted": 1101.44,
      |   "principalChargeMainTr": "4700",
      |   "principalChargeBillingFrom": "2022-10-30",
      |   "principalChargeBillingTo": "2022-10-30",
      |   "principalChargeDueDate": "2022-10-30",
      |   "supplement": true
      |}
      |""".stripMargin
  )

  private val fullHipModel: HipLppDetails = HipLppDetails(
    principalChargeReference = "1234567890",
    penaltyCategory = hipPenaltyDetails.latePayment.LPPPenaltyCategoryEnum.FirstPenalty,
    penaltyStatus = Some(hipPenaltyDetails.latePayment.LPPPenaltyStatusEnum.Posted),
    penaltyAmountAccruing = BigDecimal(1101.44),
    penaltyAmountPosted = 1101.44,
    penaltyAmountPaid = Some(1001.45),
    penaltyAmountOutstanding = Some(99.99),
    lpp1LRCalculationAmt = Some(144.21),
    lpp1LRDays = Some("15"),
    lpp1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
    lpp1HRCalculationAmt = Some(144.21),
    lpp1HRDays = Some("31"),
    lpp1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
    lpp2Days = Some("31"),
    lpp2Percentage = Some(BigDecimal(4.00).setScale(2)),
    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
    penaltyChargeReference = Some("12345678901234"),
    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
    appealInformation = Some(
      Seq(
        hipPenaltyDetails.appealInfo.AppealInformationType(
          appealStatus = Some(AppealStatusEnum.Unappealable),
          appealLevel = Some(hipPenaltyDetails.appealInfo.AppealLevelEnum.HMRC),
          appealDescription = Some("Some value")))),
    principalChargeDocNumber = Some("DOC1"),
    principalChargeMainTr = VATReturnCharge,
    principalChargeSubTr = Some("SUB1"),
    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
    principalChargeDueDate = LocalDate.of(2022, 10, 30),
    principalChargeLatestClearing = Some(LocalDate.of(2022, 10, 30)),
    timeToPay = Some(Seq(TimeToPay(
      ttpStartDate = Some(LocalDate.of(2022, 10, 30)),
      ttpEndDate = Some(LocalDate.of(2022, 10, 30)),
      ttpProposalDate = Some(LocalDate.of(2022, 10, 30)),
      ttpAgreementDate = Some(LocalDate.of(2022, 10, 30))
    ))),
    supplement = true,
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

  private val hipModelWithNulls: HipLppDetails = HipLppDetails(
    principalChargeReference = "1234567890",
    penaltyCategory = hipPenaltyDetails.latePayment.LPPPenaltyCategoryEnum.FirstPenalty,
    penaltyStatus = None,
    penaltyAmountAccruing = BigDecimal(1101.44),
    accrualsPaused = None,
    penaltyAmountPosted = 1101.44,
    penaltyAmountPaid = None,
    penaltyAmountOutstanding = None,
    lpp1LRCalculationAmt = None,
    lpp1LRDays = None,
    lpp1LRPercentage = None,
    lpp1HRCalculationAmt = None,
    lpp1HRDays = None,
    lpp1HRPercentage = None,
    lpp2Days = None,
    lpp2Percentage = None,
    penaltyChargeCreationDate = None,
    communicationsDate = None,
    penaltyChargeReference = None,
    penaltyChargeDueDate = None,
    appealInformation = None,
    principalChargeDocNumber = None,
    principalChargeMainTr = VATReturnCharge,
    chargeClassificationValue = None,
    principalChargeSubTr = None,
    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
    principalChargeDueDate = LocalDate.of(2022, 10, 30),
    parentFormalStandover = None,
    parentInformalStandover = None,
    penaltyInformalStandover = None,
    informalStandoverDates = None,
    principalChargeLatestClearing = None,
    ttpForParent = None,
    ttpStartDateForParent = None,
    ttpEndDateForParent = None,
    ttpForPenalty = None,
    ttpStartDateForPenalty = None,
    ttpEndDateForPenalty = None,
    timeToPay = None,
    supplement = true
  )

  private val fullNonHipJson: JsValue = Json.parse(
    """
      |{
      |   "penaltyCategory": "LPP1",
      |   "penaltyChargeReference": "12345678901234",
      |   "principalChargeReference": "1234567890",
      |   "penaltyChargeCreationDate": "2022-10-30",
      |   "penaltyStatus": "P",
      |   "appealInformation": [
      |     {
      |       "appealStatus": "99",
      |       "appealLevel": "01",
      |       "appealDescription": "Some value"
      |     }
      |   ],
      |   "principalChargeBillingFrom": "2022-10-30",
      |   "principalChargeBillingTo": "2022-10-30",
      |   "principalChargeDueDate": "2022-10-30",
      |   "communicationsDate": "2022-10-30",
      |   "penaltyAmountOutstanding": 99.99,
      |   "penaltyAmountPosted": 1101.44,
      |   "penaltyAmountPaid": 1001.45,
      |   "LPP1LRDays": "15",
      |   "LPP1HRDays": "31",
      |   "LPP2Days": "31",
      |   "LPP1HRCalculationAmount": 144.21,
      |   "LPP1LRCalculationAmount": 144.21,
      |   "LPP2Percentage": 4.00,
      |   "LPP1LRPercentage": 2.00,
      |   "LPP1HRPercentage": 2.00,
      |   "penaltyChargeDueDate": "2022-10-30",
      |   "principalChargeLatestClearing": "2022-10-30",
      |   "penaltyAmountAccruing": 1101.44,
      |   "principalChargeMainTransaction": "4700",
      |   "vatOutstandingAmount": 1000,
      |   "supplement": true,
      |   "accrualsPaused": true,
      |   "chargeClassificationValue": "0",
      |   "parentFormalStandover": 144.21,
      |   "parentInformalStandover": 144.21,
      |   "penaltyInformalStandover": 144.21,
      |   "informalStandoverDates": [
      |     {
      |       "informalStandoverStartDate": "2022-10-30",
      |       "informalStandoverEndDate": "2022-10-30"
      |     }
      |   ],
      |   "ttpForParent": true,
      |   "ttpStartDateForParent": "2022-10-30",
      |   "ttpEndDateForParent": "2022-10-30",
      |   "ttpForPenalty": true,
      |   "ttpStartDateForPenalty": "2022-10-30",
      |   "ttpEndDateForPenalty": "2022-10-30",
      |   "principalChargeDocNumber": "DOC1",
      |   "principalChargeSubTransaction": "SUB1",
      |   "timeToPay":  [
      |     {
      |       "TTPStartDate": "2022-10-30",
      |       "TTPEndDate": "2022-10-30",
      |       "TTPProposalDate": "2022-10-30",
      |       "TTPAgreementDate": "2022-10-30"
      |     }
      |   ]
      |}
      |""".stripMargin
  )

  private val nonHipJsonWithMissingOptionalFields: JsValue = Json.parse(
    """
      |{
      |   "penaltyCategory": "LPP1",
      |   "principalChargeReference": "1234567890",
      |   "penaltyStatus": "P",
      |   "principalChargeBillingFrom": "2022-10-30",
      |   "principalChargeBillingTo": "2022-10-30",
      |   "principalChargeDueDate": "2022-10-30",
      |   "penaltyAmountAccruing": 1101.44,
      |   "penaltyAmountPosted": 1101.44,
      |   "principalChargeMainTransaction": "4700",
      |   "supplement": true
      |}
      |""".stripMargin
  )

  private val fullNonHipModel: NonHipLppDetails = NonHipLppDetails(
    penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
    penaltyChargeReference = Some("12345678901234"),
    principalChargeReference = "1234567890",
    penaltyChargeCreationDate = Some(LocalDate.of(2022, 10, 30)),
    penaltyStatus = LPPPenaltyStatusEnum.Posted,
    penaltyAmountAccruing = BigDecimal(1101.44),
    accrualsPaused = Some(true),
    penaltyAmountPosted = 1101.44,
    penaltyAmountOutstanding = Some(99.99),
    penaltyAmountPaid = Some(1001.45),
    principalChargeMainTransaction = VATReturnCharge,
    chargeClassificationValue = Some("0"),
    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
    principalChargeDueDate = LocalDate.of(2022, 10, 30),
    parentFormalStandover = Some(144.21),
    parentInformalStandover = Some(144.21),
    penaltyInformalStandover = Some(144.21),
    informalStandoverDates = Some(Seq(InformalStandoverDates(
      informalStandoverStartDate = Some(LocalDate.of(2022, 10, 30)),
      informalStandoverEndDate = Some(LocalDate.of(2022, 10, 30))
    ))),
    LPP1LRDays = Some("15"),
    LPP1HRDays = Some("31"),
    LPP2Days = Some("31"),
    LPP1HRCalculationAmount = Some(144.21),
    LPP1LRCalculationAmount = Some(144.21),
    LPP2Percentage = Some(BigDecimal(4.00).setScale(2)),
    LPP1LRPercentage = Some(BigDecimal(2.00).setScale(2)),
    LPP1HRPercentage = Some(BigDecimal(2.00).setScale(2)),
    communicationsDate = Some(LocalDate.of(2022, 10, 30)),
    penaltyChargeDueDate = Some(LocalDate.of(2022, 10, 30)),
    appealInformation = Some(
      Seq(
        AppealInformationType(
          appealStatus = Some(AppealStatusEnum.Unappealable),
          appealLevel = Some(AppealLevelEnum.HMRC),
          appealDescription = Some("Some value")))),
    principalChargeLatestClearing = Some(LocalDate.of(2022, 10, 30)),
    ttpForParent = Some(true),
    ttpStartDateForParent = Some(LocalDate.of(2022, 10, 30)),
    ttpEndDateForParent = Some(LocalDate.of(2022, 10, 30)),
    ttpForPenalty = Some(true),
    ttpStartDateForPenalty = Some(LocalDate.of(2022, 10, 30)),
    ttpEndDateForPenalty = Some(LocalDate.of(2022, 10, 30)),
    vatOutstandingAmount = Some(1000),
    metadata = LPPDetailsMetadata(
      timeToPay = Some(Seq(getPenaltyDetails.latePayment.TimeToPay(
        TTPStartDate = Some(LocalDate.of(2022, 10, 30)),
        TTPEndDate = Some(LocalDate.of(2022, 10, 30)),
        TTPProposalDate = Some(LocalDate.of(2022, 10, 30)),
        TTPAgreementDate = Some(LocalDate.of(2022, 10, 30))
      ))),
      principalChargeDocNumber = Some("DOC1"),
      principalChargeSubTransaction = Some("SUB1")
    ),
    supplement = true
  )

  private val nonHipModelWithNulls: NonHipLppDetails = NonHipLppDetails(
    penaltyCategory = LPPPenaltyCategoryEnum.FirstPenalty,
    penaltyChargeReference = None,
    principalChargeReference = "1234567890",
    penaltyChargeCreationDate = None,
    penaltyStatus = LPPPenaltyStatusEnum.Posted,
    penaltyAmountAccruing = BigDecimal(1101.44),
    accrualsPaused = None,
    penaltyAmountPosted = 1101.44,
    penaltyAmountOutstanding = None,
    penaltyAmountPaid = None,
    principalChargeMainTransaction = VATReturnCharge,
    chargeClassificationValue = None,
    principalChargeBillingFrom = LocalDate.of(2022, 10, 30),
    principalChargeBillingTo = LocalDate.of(2022, 10, 30),
    principalChargeDueDate = LocalDate.of(2022, 10, 30),
    parentFormalStandover = None,
    parentInformalStandover = None,
    penaltyInformalStandover = None,
    informalStandoverDates = None,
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
    appealInformation = None,
    principalChargeLatestClearing = None,
    ttpForParent = None,
    ttpStartDateForParent = None,
    ttpEndDateForParent = None,
    ttpForPenalty = None,
    ttpStartDateForPenalty = None,
    ttpEndDateForPenalty = None,
    vatOutstandingAmount = None,
    metadata = LPPDetailsMetadata(
      principalChargeDocNumber = None,
      principalChargeSubTransaction = None
    ),
    supplement = true
  )

  "LPPDetails in the HIP directory" should {
    "be readable from JSON" when {
      "all fields are filled" in {
        val result: JsResult[HipLppDetails] = Json.fromJson(fullHipJson)(HipLppDetails.format)

        result.isSuccess shouldBe true
        result.get shouldBe fullHipModel
      }

      "all optional fields are missing" in {
        val result: JsResult[HipLppDetails] = Json.fromJson(hipJsonWithMissingOptionalFields)(HipLppDetails.format)

        result.isSuccess shouldBe true
        result.get shouldBe hipModelWithNulls
      }
    }

    "be writable to JSON" when {
      "writing a full model" in {
        val result: JsValue = Json.toJson(fullHipModel)(HipLppDetails.format)

        result shouldBe fullHipJson
      }

      "when the optional fields in the model are empty" in {
        val result: JsValue = Json.toJson(hipModelWithNulls)(HipLppDetails.format)

        result shouldBe hipJsonWithMissingOptionalFields
      }
    }
  }

  "LPPDetails in the non-HIP directory" should {
    "be readable from JSON" when {
      "all fields are filled" in {
        val result: JsResult[NonHipLppDetails] = Json.fromJson(fullNonHipJson)(NonHipLppDetails.format)

        result.isSuccess shouldBe true
        result.get shouldBe fullNonHipModel
      }

      "all optional fields are missing" in {
        val result: JsResult[NonHipLppDetails] = Json.fromJson(nonHipJsonWithMissingOptionalFields)(NonHipLppDetails.format)

        result.isSuccess shouldBe true
        result.get shouldBe nonHipModelWithNulls
      }
    }

    "be writable to JSON" when {
      "writing a full model" in {
        val result: JsValue = Json.toJson(fullNonHipModel)(NonHipLppDetails.format)

        result shouldBe fullNonHipJson
      }

      "when the optional fields in the model are empty" in {
        val result: JsValue = Json.toJson(nonHipModelWithNulls)(NonHipLppDetails.format)

        result shouldBe nonHipJsonWithMissingOptionalFields
      }
    }
  }

  private val firstStageRejectedAppeal = AppealInformationType(
    appealStatus = Some(AppealStatusEnum.Rejected),
    appealLevel = Some(AppealLevelEnum.HMRC),
    appealDescription = Some("Some value")
  )
  private val secondStageRejectedAppeal = AppealInformationType(
    appealStatus = Some(AppealStatusEnum.Rejected),
    appealLevel = Some(AppealLevelEnum.TribunalOrSecond),
    appealDescription = Some("Some value")
  )

  private def firstStageAppealWithStatus(status: AppealStatusEnum.Value) = AppealInformationType(
    appealStatus = Some(status),
    appealLevel = Some(AppealLevelEnum.HMRC),
    appealDescription = Some("Some value")
  )

  ".hasNoAppealsOrOnlyFirstStageRejectedAppeals" should {
    "return 'true'" when {
      "'appealInformation' is None" in {
        fullNonHipModel.copy(appealInformation = None).hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe true
      }
      "'appealInformation' is an empty Seq" in {
        fullNonHipModel.copy(appealInformation = Some(Seq.empty)).hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe true
      }
      "'appealInformation' contains a first stage appeal that was rejected" in {
        fullNonHipModel.copy(appealInformation = Some(Seq(firstStageRejectedAppeal))).hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe true
      }
      "'appealInformation' contains multiple first stage appeals that were all rejected" in {
        fullNonHipModel
          .copy(appealInformation = Some(Seq(firstStageRejectedAppeal, firstStageRejectedAppeal)))
          .hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe true
      }
    }

    "return 'false'" when {
      "'appealInformation' contains a non-first stage appeal that was rejected" in {
        fullNonHipModel
          .copy(appealInformation = Some(Seq(firstStageRejectedAppeal, secondStageRejectedAppeal)))
          .hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe false
      }
      val unappealableStatuses = AppealStatusEnum.allStatuses.filterNot(_ == AppealStatusEnum.Rejected)
      unappealableStatuses.foreach { status =>
        s"'appealInformation' contains a first stage appeal with status '$status' (a non-rejected status)" in {
          fullNonHipModel
            .copy(appealInformation = Some(Seq(firstStageAppealWithStatus(status), firstStageRejectedAppeal)))
            .hasNoAppealsOrOnlyFirstStageRejectedAppeals shouldBe false
        }
      }
    }
  }

  ".hasNoAppeals" should {
    "return 'true'" when {
      "'appealInformation' is None" in {
        fullNonHipModel.copy(appealInformation = None).hasNoAppeals shouldBe true
      }
      "'appealInformation' is an empty Seq" in {
        fullNonHipModel.copy(appealInformation = Some(Seq.empty)).hasNoAppeals shouldBe true
      }
    }

    "return 'false'" when {
      "'appealInformation' contains any data" in {
        fullNonHipModel.copy(appealInformation = Some(Seq(firstStageRejectedAppeal))).hasNoAppeals shouldBe false
      }
    }
  }

}
