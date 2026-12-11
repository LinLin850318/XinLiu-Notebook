package com.notebook.dlam.literature.util

/** 网络请求结果封装 */
sealed class NetworkResult<out T> {
    /** 成功 */
    data class Success<T>(val data: T) : NetworkResult<T>()

    /** 失败 */
    data class Error(val message: String) : NetworkResult<Nothing>()
}
