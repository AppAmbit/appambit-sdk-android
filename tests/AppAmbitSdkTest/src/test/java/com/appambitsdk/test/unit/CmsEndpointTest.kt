package com.appambitsdk.test.unit

import com.appambit.sdk.services.endpoints.CmsEndpoint
import com.appambit.sdk.utils.UrlQueryBuilder
import junit.framework.TestCase.assertEquals
import org.junit.Test

class CmsEndpointTest {

    @Test
    fun `filter keys keep literal brackets`() {
        val endpoint = CmsEndpoint("posts", linkedMapOf(
            "filter[title]" to "second",
            "filter[likes][gt]" to "10"
        ))

        assertEquals("/posts?filter[likes][gt]=10&filter[title]=second", endpoint.url)
    }

    @Test
    fun `filter values are still percent encoded`() {
        val endpoint = CmsEndpoint("posts", linkedMapOf("filter[title]" to "a&b [c]"))

        assertEquals("/posts?filter[title]=a%26b%20%5Bc%5D", endpoint.url)
    }

    @Test
    fun `search keeps brackets and adds q`() {
        val endpoint = CmsEndpoint("posts", "hello world", linkedMapOf("filter[category][in]" to "a,b"))

        assertEquals("/posts/search?filter[category][in]=a%2Cb&q=hello%20world", endpoint.url)
    }

    @Test
    fun `generic query builder still encodes brackets`() {
        assertEquals("/x?a%5Bb%5D=1", UrlQueryBuilder.append("/x", mapOf("a[b]" to "1")))
    }
}
