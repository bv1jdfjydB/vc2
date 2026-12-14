package com.example.data.repository

data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
)

object AuthValidationUtils {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,64}$")
    private val PHONE_REGEX = Regex("^[+]?[0-9\\s\\-]{8,15}$")

    /**
     * Validate Email format (flexible for optional fields)
     */
    fun validateEmail(email: String): ValidationResult {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(isValid = true)
        }
        if (!trimmed.contains("@") && trimmed.length < 3) {
            return ValidationResult(isValid = false, errorMessage = "Please enter a valid email / يرجى كتابة بريد صالح")
        }
        return ValidationResult(isValid = true)
    }

    /**
     * Strict validation for required email fields (e.g. Firebase password reset)
     */
    fun validateRequiredEmail(email: String): ValidationResult {
        val trimmed = email.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(
                isValid = false,
                errorMessage = "يرجى إدخال البريد الإلكتروني المرتبط بحسابك"
            )
        }
        if (!EMAIL_REGEX.matches(trimmed)) {
            return ValidationResult(
                isValid = false,
                errorMessage = "صيغة البريد الإلكتروني غير صالحة (مثال: name@example.com)"
            )
        }
        return ValidationResult(isValid = true)
    }

    /**
     * Validate Password requirements (flexible)
     */
    fun validatePassword(password: String): ValidationResult {
        if (password.isNotEmpty() && password.length < 4) {
            return ValidationResult(isValid = false, errorMessage = "Password must be at least 4 characters / كلمة المرور 4 أحرف على الأقل")
        }
        return ValidationResult(isValid = true)
    }

    /**
     * Validate Phone Number format
     */
    fun validatePhoneNumber(phone: String): ValidationResult {
        val trimmed = phone.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(isValid = false, errorMessage = "Phone number cannot be empty / يرجى إدخال رقم الهاتف")
        }
        if (!PHONE_REGEX.matches(trimmed) && trimmed.length < 6) {
            return ValidationResult(isValid = false, errorMessage = "Please enter a valid phone number / يرجى إدخال رقم هاتف صالح")
        }
        return ValidationResult(isValid = true)
    }

    /**
     * Validate Full Name
     */
    fun validateFullName(name: String): ValidationResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(isValid = true)
        }
        return ValidationResult(isValid = true)
    }
}
