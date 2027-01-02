package com.slideindex.app.eta.data.provider

import com.slideindex.app.eta.data.model.ApiProtocol
import com.slideindex.app.eta.data.model.ProviderSourceTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class BuiltinProvidersTest {

    @Test
    fun builtInIdsAndSortOrdersAreUnique() {
        val providers = BuiltinProviders.PROVIDERS
        assertEquals(providers.size, providers.map { it.id }.distinct().size)
        assertEquals(providers.size, providers.map { it.sortOrder }.distinct().size)
    }

    @Test
    fun aiApiNetworkKeepsItsOwnAddressAndBrand() {
        val provider = BuiltinProviders.providerById(BuiltinProviders.AIAPI_NETWORK_ID)
        assertNotNull(provider)
        assertEquals("https://api.aiapi.network/v1", provider!!.baseUrl)
        assertEquals(ProviderSourceTypes.AIAPI_NETWORK, ProviderSourceRegistry.resolve(provider))
        assertEquals(
            "https://api.aiapi.network",
            BuiltinProviders.switchBaseUrlForProtocol(
                provider.id,
                provider.baseUrl,
                ApiProtocol.ANTHROPIC_MESSAGES,
            ),
        )
    }
}
