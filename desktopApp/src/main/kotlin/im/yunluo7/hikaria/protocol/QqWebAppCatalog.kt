// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

import im.yunluo7.hikaria.model.QqWebAppTarget
import kotlin.math.abs

object QqWebAppCatalog {
    const val QQ_WEB_USER_AGENT = "QQ/8.9.63.11390"

    fun groupEssence(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "群精华",
            url = "https://qun.qq.com/essence/index?gc=$gid",
            cookieDomain = "qun.qq.com",
        )
    }

    fun groupAlbum(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "群相册",
            url = "https://h5.qzone.qq.com/groupphoto/album?inqq=1&groupId=$gid",
            cookieDomain = "qzone.qq.com",
        )
    }

    fun groupHonor(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "群荣誉",
            url = "https://qun.qq.com/interactive/qunhonor?gc=$gid",
            cookieDomain = "qun.qq.com",
        )
    }

    fun groupActiveData(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "成员活跃数据",
            url = "https://qun.qq.com/m/qun/activedata/active.html?gc=$gid",
            cookieDomain = "qun.qq.com",
        )
    }

    fun groupLuckyWord(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "群幸运字符",
            url = "https://qun.qq.com/v2/luckyword/index?qunid=$gid",
            cookieDomain = "qun.qq.com",
        )
    }

    fun groupHomework(groupId: Long): QqWebAppTarget {
        val gid = abs(groupId)
        return QqWebAppTarget(
            title = "群作业",
            url = "https://qun.qq.com/homework/p/features/#?gid=$gid",
            cookieDomain = "qun.qq.com",
            userAgent = QQ_WEB_USER_AGENT,
        )
    }

    fun qzoneUser(uin: Long, title: String = "QQ 空间"): QqWebAppTarget {
        val rawUin = abs(uin)
        return QqWebAppTarget(
            title = title.ifBlank { "QQ 空间" },
            url = "https://user.qzone.qq.com/$rawUin",
            cookieDomain = "qzone.qq.com",
        )
    }
}
