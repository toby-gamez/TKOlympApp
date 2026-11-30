package com.tkolymp.shared.storage

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.interpretObjCPointerOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.Foundation.NSData
import platform.Foundation.NSMutableDictionary
import kotlinx.cinterop.ObjCObject
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemDelete
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecValueData

@OptIn(ExperimentalForeignApi::class)
actual class TokenStorage actual constructor(platformContext: Any) : ITokenStorage {

    private val service = "com.tkolymp.tkolympapp"
    private val jwtAccount = "jwt"

    // Every request asks for the token; a keychain lookup is an IPC round trip. A missing token is not cached,
    // because a lookup can also fail temporarily.
    private val mutex = Mutex()
    private var cached: String? = null

    actual override suspend fun saveToken(token: String) = mutex.withLock {
        cached = token
        val data = (token as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: return@withLock
        keychainDelete(jwtAccount)
        val query = NSMutableDictionary().apply {
            cfString(kSecClass)?.let { setObject(cfAny(kSecClassGenericPassword), forKey = it) }
            cfString(kSecAttrService)?.let { setObject(service, forKey = it) }
            cfString(kSecAttrAccount)?.let { setObject(jwtAccount, forKey = it) }
            cfString(kSecValueData)?.let { setObject(data, forKey = it) }
        }
        query.asCFDictionary { SecItemAdd(it, null) }
        Unit
    }

    actual override suspend fun getToken(): String? = mutex.withLock {
        cached ?: readToken()?.also { cached = it }
    }

    private fun readToken(): String? {
        val query = NSMutableDictionary().apply {
            cfString(kSecClass)?.let { setObject(cfAny(kSecClassGenericPassword), forKey = it) }
            cfString(kSecAttrService)?.let { setObject(service, forKey = it) }
            cfString(kSecAttrAccount)?.let { setObject(jwtAccount, forKey = it) }
            cfString(kSecMatchLimit)?.let { setObject(cfAny(kSecMatchLimitOne), forKey = it) }
        }
        val data = keychainCopyData(query) ?: return null
        return NSString.create(data = data, encoding = NSUTF8StringEncoding) as? String
    }

    actual override suspend fun clear() = mutex.withLock {
        cached = null
        keychainDelete(jwtAccount)
    }

    private fun keychainDelete(account: String) {
        val query = NSMutableDictionary().apply {
            cfString(kSecClass)?.let { setObject(cfAny(kSecClassGenericPassword), forKey = it) }
            cfString(kSecAttrService)?.let { setObject(service, forKey = it) }
            cfString(kSecAttrAccount)?.let { setObject(account, forKey = it) }
        }
        query.asCFDictionary { SecItemDelete(it) }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun cfString(ptr: platform.CoreFoundation.CFStringRef?): NSString? =
    ptr?.let { interpretObjCPointerOrNull<NSString>(it.rawValue) }

@OptIn(ExperimentalForeignApi::class)
private fun cfAny(ptr: kotlinx.cinterop.CPointer<*>?): ObjCObject? =
    ptr?.let { interpretObjCPointerOrNull<ObjCObject>(it.rawValue) }
