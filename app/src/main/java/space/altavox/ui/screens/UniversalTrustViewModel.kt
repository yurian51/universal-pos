package space.altavox.ui.screens

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.remote.TrustDocumentStorageRepository
import space.altavox.data.remote.TrustVerificationRepository
import space.altavox.domain.identity.BusinessEntityType
import space.altavox.domain.identity.BusinessOwnerRecord
import space.altavox.domain.identity.BusinessVerificationProfile
import space.altavox.domain.identity.IdentityDocumentReference
import space.altavox.domain.identity.IdentityDocumentType
import space.altavox.domain.identity.IndividualIdentityProfile
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

data class TrustOwnerDraft(
    val id: String = UUID.randomUUID().toString(),
    val fullName: String = "",
    val ownershipPercent: String = "100",
    val isBeneficialOwner: Boolean = true
)

data class UniversalTrustUiState(
    val kycFullName: String = "",
    val kycDateOfBirth: String = "",
    val kycNationality: String = "TZ",
    val kycPhone: String = "",
    val kycAddress: String = "",
    val kycDocumentType: IdentityDocumentType = IdentityDocumentType.NATIONAL_ID,
    val kycDocumentExpiry: String = "",
    val kycDocument: IdentityDocumentReference? = null,
    val kybLegalName: String = "",
    val kybTradingName: String = "",
    val kybEntityType: BusinessEntityType = BusinessEntityType.LIMITED_COMPANY,
    val kybRegistrationNumber: String = "",
    val kybTin: String = "",
    val kybLicenceNumber: String = "",
    val kybCountryCode: String = "TZ",
    val kybAddress: String = "",
    val kybDocumentReferences: List<String> = emptyList(),
    val kybOwners: List<TrustOwnerDraft> = listOf(TrustOwnerDraft()),
    val ownershipDisclosureComplete: Boolean = true,
    val isUploading: Boolean = false,
    val isSubmitting: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class UniversalTrustViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val verificationRepository: TrustVerificationRepository,
    private val documentStorageRepository: TrustDocumentStorageRepository
) : ViewModel() {
    private val _state = MutableStateFlow(UniversalTrustUiState())
    val state: StateFlow<UniversalTrustUiState> = _state.asStateFlow()

    fun updateKycFullName(value: String) = mutate { copy(kycFullName = value) }
    fun updateKycDateOfBirth(value: String) = mutate { copy(kycDateOfBirth = value) }
    fun updateKycNationality(value: String) = mutate { copy(kycNationality = value) }
    fun updateKycPhone(value: String) = mutate { copy(kycPhone = value) }
    fun updateKycAddress(value: String) = mutate { copy(kycAddress = value) }
    fun updateKycDocumentType(value: IdentityDocumentType) = mutate { copy(kycDocumentType = value) }
    fun updateKycDocumentExpiry(value: String) = mutate { copy(kycDocumentExpiry = value) }

    fun updateKybLegalName(value: String) = mutate { copy(kybLegalName = value) }
    fun updateKybTradingName(value: String) = mutate { copy(kybTradingName = value) }
    fun updateKybEntityType(value: BusinessEntityType) = mutate { copy(kybEntityType = value) }
    fun updateKybRegistrationNumber(value: String) = mutate { copy(kybRegistrationNumber = value) }
    fun updateKybTin(value: String) = mutate { copy(kybTin = value) }
    fun updateKybLicenceNumber(value: String) = mutate { copy(kybLicenceNumber = value) }
    fun updateKybCountryCode(value: String) = mutate { copy(kybCountryCode = value) }
    fun updateKybAddress(value: String) = mutate { copy(kybAddress = value) }
    fun updateOwnershipDisclosureComplete(value: Boolean) =
        mutate { copy(ownershipDisclosureComplete = value) }

    fun addOwner() = mutate {
        if (kybOwners.size >= 20) this
        else copy(kybOwners = kybOwners + TrustOwnerDraft(ownershipPercent = "0"))
    }

    fun removeOwner(ownerId: String) = mutate {
        if (kybOwners.size <= 1) this
        else copy(kybOwners = kybOwners.filterNot { it.id == ownerId })
    }

    fun updateOwner(ownerId: String, transform: (TrustOwnerDraft) -> TrustOwnerDraft) = mutate {
        copy(kybOwners = kybOwners.map { owner ->
            if (owner.id == ownerId) transform(owner) else owner
        })
    }

    fun uploadKycDocument(businessId: String, uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isUploading = true, errorMessage = null, successMessage = null) }
            runCatching {
                val uploaded = documentStorageRepository.uploadKycDocument(businessId, uri)
                IdentityDocumentReference(
                    documentId = uploaded.storagePath.substringAfterLast('/'),
                    type = _state.value.kycDocumentType,
                    storagePath = uploaded.storagePath,
                    contentType = uploaded.contentType,
                    sha256Hex = uploaded.sha256Hex,
                    uploadedByUid = uploaded.uploadedByUid,
                    expiresAtEpochDay = null
                )
            }.onSuccess { document ->
                _state.update { it.copy(isUploading = false, kycDocument = document, successMessage = "KYC document uploaded securely.") }
            }.onFailure { error ->
                _state.update { it.copy(isUploading = false, errorMessage = error.message ?: "KYC document upload failed.") }
            }
        }
    }

    fun uploadKybDocument(businessId: String, uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isUploading = true, errorMessage = null, successMessage = null) }
            runCatching { documentStorageRepository.uploadKybDocument(businessId, uri) }
                .onSuccess { uploaded ->
                    _state.update {
                        it.copy(
                            isUploading = false,
                            kybDocumentReferences = (it.kybDocumentReferences + uploaded.storagePath).distinct(),
                            successMessage = "KYB document uploaded securely."
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(isUploading = false, errorMessage = error.message ?: "KYB document upload failed.") }
                }
        }
    }

    fun submitKyc(businessId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null, successMessage = null) }
            runCatching {
                val current = _state.value
                val uid = auth.currentUser?.uid ?: error("Authentication required.")
                val dob = LocalDate.parse(current.kycDateOfBirth.trim()).toEpochDay()
                val expiry = current.kycDocumentExpiry.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.let { LocalDate.parse(it).toEpochDay() }
                val document = current.kycDocument?.copy(expiresAtEpochDay = expiry)
                val profile = IndividualIdentityProfile(
                    subjectId = uid,
                    businessId = businessId,
                    fullLegalName = current.kycFullName,
                    dateOfBirthEpochDay = dob,
                    nationalityCode = current.kycNationality,
                    phoneE164 = current.kycPhone,
                    residentialAddress = current.kycAddress,
                    document = document
                )
                verificationRepository.submitKycCase(profile)
            }.onSuccess { caseId ->
                _state.update { it.copy(isSubmitting = false, successMessage = "KYC submitted. Reference: $caseId") }
            }.onFailure { error ->
                _state.update { it.copy(isSubmitting = false, errorMessage = error.message ?: "KYC submission failed.") }
            }
        }
    }

    fun submitKyb(businessId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, errorMessage = null, successMessage = null) }
            runCatching {
                val current = _state.value
                val owners = current.kybOwners.map { owner ->
                    val basisPoints = owner.ownershipPercent.trim().toBigDecimal()
                        .movePointRight(2)
                        .setScale(0, RoundingMode.UNNECESSARY)
                        .intValueExact()
                    BusinessOwnerRecord(
                        ownerId = owner.id,
                        fullLegalName = owner.fullName,
                        ownershipBasisPoints = basisPoints,
                        isBeneficialOwner = owner.isBeneficialOwner
                    )
                }
                val profile = BusinessVerificationProfile(
                    businessId = businessId,
                    legalName = current.kybLegalName,
                    tradingName = current.kybTradingName,
                    entityType = current.kybEntityType,
                    registrationNumber = current.kybRegistrationNumber,
                    taxIdentificationNumber = current.kybTin,
                    businessLicenceNumber = current.kybLicenceNumber,
                    countryCode = current.kybCountryCode,
                    registeredAddress = current.kybAddress,
                    owners = owners,
                    ownershipDisclosureComplete = current.ownershipDisclosureComplete,
                    documentReferences = current.kybDocumentReferences
                )
                verificationRepository.submitKybCase(profile)
            }.onSuccess { caseId ->
                _state.update { it.copy(isSubmitting = false, successMessage = "KYB submitted. Reference: $caseId") }
            }.onFailure { error ->
                _state.update { it.copy(isSubmitting = false, errorMessage = error.message ?: "KYB submission failed.") }
            }
        }
    }

    fun clearMessages() = mutate { copy(successMessage = null, errorMessage = null) }

    private inline fun mutate(crossinline transform: UniversalTrustUiState.() -> UniversalTrustUiState) {
        _state.update { current -> current.transform() }
    }
}
