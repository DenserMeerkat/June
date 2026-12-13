package com.denser.june.di

import com.denser.june.presentation.utils.FossLocationProvider
import com.denser.june.presentation.utils.FossUpdateChecker
import com.denser.june.presentation.utils.LocationProvider
import com.denser.june.presentation.utils.MockableUpdateChecker
import com.denser.june.presentation.utils.UpdateChecker
import com.denser.june.core.domain.billing.BillingHandler
import com.denser.june.billing.BillingHandlerImpl
import org.koin.dsl.module

val flavorModule = module {
    single<UpdateChecker> { MockableUpdateChecker(FossUpdateChecker(get(), get()), get()) }
    single<LocationProvider> { FossLocationProvider() }
    single<BillingHandler> { BillingHandlerImpl() }
}
