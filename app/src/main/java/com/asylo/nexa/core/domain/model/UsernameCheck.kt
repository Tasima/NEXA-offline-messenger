// UsernameCheck - Result of validating a requested username on this phone.
package com.asylo.nexa.core.domain.model

enum class UsernameCheck { Blank, TooLong, Reserved, Taken, Available, CheckFailed }

enum class ReduceMotion { System, On, Off }
