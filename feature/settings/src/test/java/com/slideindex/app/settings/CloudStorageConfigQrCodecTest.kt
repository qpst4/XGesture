package com.slideindex.app.settings

import com.slideindex.app.cloudstorage.S3StorageConfig
import com.slideindex.app.cloudstorage.WebDavStorageConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudStorageConfigQrCodecTest {

    @Test
    fun webdav_roundTripsWithoutCarryingId() {
        val original = WebDavStorageConfig(
            id = "old-id",
            displayName = "坚果云",
            baseDir = "/xgesture",
            server = "https://dav.jianguoyun.com/dav/",
            username = "a@example.com",
            password = "app-password",
            userAgent = "XGesture",
        )

        val decoded = CloudStorageConfigQrCodec.decode(
            CloudStorageConfigQrCodec.encode(original),
            id = "editor-id",
        )

        assertTrue(decoded is WebDavStorageConfig)
        decoded as WebDavStorageConfig
        assertEquals("editor-id", decoded.id)
        assertEquals(original.copy(id = "editor-id"), decoded)
    }

    @Test
    fun s3_roundTripsAllFields() {
        val original = S3StorageConfig(
            id = "old-id",
            displayName = "我的 S3",
            baseDir = "/backup-root",
            endpoint = "oss-cn-hangzhou.aliyuncs.com",
            accessKey = "ak",
            secretKey = "sk",
            bucket = "my-bucket",
            region = "cn-hangzhou",
            pathStyle = true,
            userAgent = "UA",
        )

        val decoded = CloudStorageConfigQrCodec.decode(
            CloudStorageConfigQrCodec.encode(original),
            id = "editor-id",
        )

        assertEquals(original.copy(id = "editor-id"), decoded)
    }

    @Test
    fun acceptsClipShareWebDavQrJson() {
        // ClipShare 的 WebDAVConfig.toJson()：没有 type，字段名与本项目一致。
        val raw = """
            {"displayName":"nc","server":"https://dav.example.com/dav/","username":"alice",
             "password":"secret","baseDir":"/cebian","userAgent":null}
        """.trimIndent()

        val decoded = CloudStorageConfigQrCodec.decode(raw, id = "id") as WebDavStorageConfig

        assertEquals("nc", decoded.displayName)
        assertEquals("https://dav.example.com/dav/", decoded.server)
        assertEquals("alice", decoded.username)
        assertEquals("secret", decoded.password)
        assertEquals("/cebian", decoded.baseDir)
        assertNull(decoded.userAgent)
    }

    @Test
    fun acceptsClipShareS3QrJsonFieldNames() {
        val raw = """
            {"type":"s3","endPoint":"https://s3.example.com","accessKey":"ak","secretKey":"sk",
             "bucketName":"bucket","displayName":"s3","baseDir":"/cebian","pathStyle":true,
             "region":null,"userAgent":null}
        """.trimIndent()

        val decoded = CloudStorageConfigQrCodec.decode(raw, id = "id") as S3StorageConfig

        assertEquals("https://s3.example.com", decoded.endpoint)
        assertEquals("bucket", decoded.bucket)
        assertEquals("ak", decoded.accessKey)
        assertEquals("sk", decoded.secretKey)
        assertTrue(decoded.pathStyle)
        assertNull(decoded.region)
    }

    @Test
    fun rejectsUnrelatedQrText() {
        assertNull(CloudStorageConfigQrCodec.decode("https://example.com", "id"))
        assertNull(CloudStorageConfigQrCodec.decode("{\"hello\":\"world\"}", "id"))
        assertNull(CloudStorageConfigQrCodec.decode("", "id"))
    }
}
