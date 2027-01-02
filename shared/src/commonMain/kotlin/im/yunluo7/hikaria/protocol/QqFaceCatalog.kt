// SPDX-FileCopyrightText: 2026 7yunluo
// SPDX-License-Identifier: GPL-3.0-or-later

package im.yunluo7.hikaria.protocol

data class QqSuperEmojiSpec(
    val faceId: Int,
    val packId: Int,
    val lottieId: Int,
    val lottieType: Int = 1,
    val randomMax: Int? = null,
)

data class QqSuperEmojiLottiePaths(
    val primaryAssetPath: String,
    val resultAssetPath: String?,
)

object QqFaceCatalog {

    val nameById: Map<Int, String> = mapOf(
        0 to "惊讶",
        1 to "撇嘴",
        2 to "色",
        3 to "发呆",
        4 to "得意",
        5 to "流泪",
        6 to "害羞",
        7 to "闭嘴",
        8 to "睡",
        9 to "大哭",
        10 to "尴尬",
        11 to "发怒",
        12 to "调皮",
        13 to "呲牙",
        14 to "微笑",
        15 to "难过",
        16 to "酷",
        18 to "抓狂",
        19 to "吐",
        20 to "偷笑",
        21 to "可爱",
        22 to "白眼",
        23 to "傲慢",
        24 to "饥饿",
        25 to "困",
        26 to "惊恐",
        27 to "流汗",
        28 to "憨笑",
        29 to "悠闲",
        30 to "奋斗",
        31 to "咒骂",
        32 to "疑问",
        33 to "嘘",
        34 to "晕",
        35 to "折磨",
        36 to "衰",
        37 to "骷髅",
        38 to "敲打",
        39 to "再见",
        41 to "发抖",
        42 to "爱情",
        43 to "跳跳",
        46 to "猪头",
        49 to "拥抱",
        50 to "人民币",
        53 to "蛋糕",
        54 to "闪电",
        55 to "炸弹",
        56 to "刀",
        57 to "足球",
        59 to "便便",
        60 to "咖啡",
        61 to "饭",
        63 to "玫瑰",
        64 to "凋谢",
        66 to "爱心",
        67 to "心碎",
        69 to "礼物",
        74 to "太阳",
        75 to "月亮",
        76 to "赞",
        77 to "踩",
        78 to "握手",
        79 to "胜利",
        81 to "女孩",
        85 to "飞吻",
        86 to "怄火",
        89 to "西瓜",
        96 to "冷汗",
        97 to "擦汗",
        98 to "抠鼻",
        99 to "鼓掌",
        100 to "糗大了",
        101 to "坏笑",
        102 to "左哼哼",
        103 to "右哼哼",
        104 to "哈欠",
        105 to "鄙视",
        106 to "委屈",
        107 to "快哭了",
        108 to "阴险",
        109 to "亲亲",
        110 to "吓",
        111 to "可怜",
        112 to "菜刀",
        113 to "啤酒",
        114 to "篮球",
        115 to "乒乓",
        116 to "示爱",
        117 to "瓢虫",
        118 to "抱拳",
        119 to "勾引",
        120 to "拳头",
        121 to "差劲",
        122 to "爱你",
        123 to "NO",
        124 to "OK",
        125 to "转圈",
        126 to "磕头",
        127 to "回头",
        128 to "跳绳",
        129 to "挥手",
        130 to "激动",
        131 to "街舞",
        132 to "献吻",
        133 to "左太极",
        134 to "右太极",
        135 to "大笑",
        136 to "双喜",
        137 to "鞭炮",
        138 to "灯笼",
        139 to "发财",
        140 to "K歌",
        141 to "包",
        142 to "邮件",
        143 to "帅",
        144 to "喝彩",
        145 to "祈祷",
        146 to "爆筋",
        147 to "棒棒糖",
        148 to "喝奶",
        149 to "面条",
        150 to "香蕉",
        151 to "飞机",
        152 to "汽车",
        153 to "火车左",
        154 to "火车中",
        155 to "火车右",
        156 to "白云",
        157 to "雨云",
        158 to "钞票",
        159 to "熊猫",
        160 to "灯泡",
        161 to "风车",
        162 to "闹钟",
        163 to "伞",
        164 to "气球",
        165 to "戒指",
        166 to "沙发",
        167 to "卷纸",
        168 to "药",
        169 to "手枪",
        170 to "青蛙",
        171 to "茶",
        172 to "眨眼睛",
        173 to "泪奔",
        174 to "无奈",
        175 to "卖萌",
        176 to "小纠结",
        177 to "喷血",
        178 to "斜眼笑",
        179 to "doge",
        180 to "惊喜",
        181 to "骚扰",
        182 to "笑哭",
        183 to "我最美",
        184 to "河蟹",
        185 to "羊驼",
        186 to "栗子",
        187 to "幽灵",
        188 to "蛋",
        189 to "加载",
        190 to "菊花",
        191 to "肥皂",
        192 to "红包",
        193 to "大笑",
        194 to "不开心",
        195 to "冷漠",
        197 to "大汗",
        198 to "呃",
        199 to "好棒",
        200 to "拜托",
        201 to "点赞",
        202 to "无聊",
        203 to "托脸",
        204 to "吃",
        205 to "送花",
        206 to "害怕",
        207 to "花痴",
        208 to "小样儿",
        209 to "眨眼",
        210 to "飙泪",
        211 to "我不看",
        212 to "托腮",
        214 to "啵啵",
        215 to "糊脸",
        216 to "拍头",
        217 to "扯一扯",
        218 to "舔一舔",
        219 to "蹭一蹭",
        220 to "拽炸天",
        221 to "顶呱呱",
        222 to "抱抱",
        223 to "暴击",
        224 to "开枪",
        225 to "撩一撩",
        226 to "拍桌",
        227 to "拍手",
        228 to "恭喜",
        229 to "干杯",
        230 to "嘲讽",
        231 to "哼",
        232 to "佛系",
        233 to "掐一掐",
        234 to "惊呆",
        235 to "颤抖",
        236 to "啃头",
        237 to "偷看",
        238 to "扇脸",
        239 to "原谅",
        240 to "喷脸",
        241 to "生日快乐",
        242 to "头撞击",
        243 to "甩头",
        244 to "扔狗",
        245 to "加油必胜",
        246 to "加油抱抱",
        247 to "口罩护体",
        260 to "搬砖中",
        261 to "忙到飞起",
        262 to "脑壳疼",
        263 to "沧桑",
        264 to "捂脸",
        265 to "辣眼睛",
        266 to "哦哟",
        267 to "头秃",
        268 to "问号脸",
        269 to "暗中观察",
        270 to "emm",
        271 to "吃瓜",
        272 to "呵呵哒",
        273 to "我酸了",
        274 to "太南了",
        276 to "辣椒酱",
        277 to "汪汪",
        278 to "汗",
        279 to "打脸",
        280 to "击掌",
        281 to "无眼笑",
        282 to "敬礼",
        283 to "狂笑",
        284 to "面无表情",
        285 to "摸鱼",
        286 to "魔鬼笑",
        287 to "哦",
        288 to "请",
        289 to "睁眼",
        290 to "敲开心",
        291 to "震惊",
        292 to "让我康康",
        293 to "摸锦鲤",
        294 to "期待",
        295 to "拿到红包",
        296 to "真好",
        297 to "拜谢",
        298 to "元宝",
        299 to "牛啊",
        300 to "胖三斤",
        301 to "好闪",
        302 to "左拜年",
        303 to "右拜年",
        304 to "红包包",
        305 to "右亲亲",
        306 to "牛气冲天",
        307 to "喵喵",
        308 to "求红包",
        309 to "谢红包",
        310 to "新年烟花",
        311 to "打call",
        312 to "变形",
        313 to "磕到了",
        314 to "仔细分析",
        315 to "加油",
        316 to "我没事",
        317 to "菜狗",
        318 to "崇拜",
        319 to "比心",
        320 to "庆祝",
        321 to "老色痞",
        322 to "拒绝",
        323 to "嫌弃",
        324 to "吃糖",
        325 to "惊吓",
        326 to "生气",
        327 to "加一",
        328 to "错号",
        329 to "对号",
        330 to "完成",
        331 to "明白",
        332 to "举牌牌",
        333 to "烟花",
        334 to "虎虎生威",
        335 to "绿马护体",
        336 to "豹富",
        337 to "花朵脸",
        338 to "我想开了",
        339 to "舔屏",
        340 to "热化了",
        341 to "打招呼",
        342 to "酸Q",
        343 to "我方了",
        344 to "大怨种",
        345 to "红包多多",
        346 to "你真棒棒",
        347 to "大展宏兔",
        348 to "福萝卜",
        349 to "坚强",
        350 to "贴贴",
        351 to "敲敲",
        352 to "眼睛",
        353 to "拜托了",
        354 to "尊嘟假嘟",
        355 to "耶",
        356 to "666",
        357 to "裂开",
        358 to "骰子",
        359 to "剪刀石头布",
        360 to "亲亲",
        361 to "狗狗笑哭",
        362 to "好兄弟",
        363 to "狗狗可怜",
        364 to "超级赞",
        365 to "狗狗生气",
        366 to "芒狗",
        367 to "狗狗疑问",
        368 to "奥特笑哭",
        369 to "彩虹",
        370 to "祝贺",
        371 to "冒泡",
        372 to "气呼呼",
        373 to "忙",
        374 to "波波流泪",
        375 to "超级鼓掌",
        376 to "跺脚",
        377 to "嗨",
        378 to "企鹅笑哭",
        379 to "企鹅流泪",
        380 to "真棒",
        381 to "路过",
        382 to "emo",
        383 to "企鹅爱心",
        384 to "晚安",
        385 to "太气了",
        386 to "呜呜呜",
        387 to "太好笑",
        388 to "太头疼",
        389 to "太赞了",
        390 to "太头秃",
        391 to "太沧桑",
        392 to "龙年快乐",
        393 to "新年中龙",
        394 to "新年大龙",
        395 to "略略略",
        396 to "狼狗",
        397 to "抛媚眼",
        398 to "超级ok",
        399 to "tui",
        400 to "快乐",
        401 to "超级转圈",
        402 to "别说话",
        403 to "出去玩",
        404 to "闪亮登场",
        405 to "好运来",
        406 to "姐是女王",
        407 to "我听听",
        408 to "臭美",
        409 to "送你花花",
        410 to "么么哒",
        411 to "一起嗨",
        412 to "开心",
        413 to "摇起来",
        415 to "划龙舟",
        416 to "中龙舟",
        417 to "大龙舟",
        418 to "填罐罐",
        419 to "火车",
        420 to "中火车",
        421 to "大火车",
        422 to "粽于等到你",
        423 to "复兴号",
        424 to "续标识",
        425 to "求放过",
        426 to "玩火",
        427 to "偷感",
        428 to "收到",
        429 to "蛇年快乐",
        430 to "蛇身",
        431 to "蛇尾",
        432 to "灵蛇献瑞",
        433 to "大鸽",
        434 to "鸽来了",
        435 to "关我鸟事",
        436 to "跟鸽走",
        437 to "鸽鸽生气",
        438 to "可靠",
        439 to "鸽瞅瞅",
        440 to "鸽喜欢",
        441 to "相信鸽",
        442 to "鸽王",
        443 to "戳一下",
        444 to "超级6",
        445 to "比个心",
        446 to "超级心碎",
        447 to "太赞了",
        448 to "放大招",
        449 to "+1",
        450 to "撇嘴",
        451 to "色",
        452 to "微笑",
        453 to "发呆",
        454 to "得意",
        455 to "害羞",
        456 to "闭嘴",
        457 to "睡",
        458 to "我吗",
        459 to "优雅",
        460 to "硬撑",
        461 to "宕机",
        462 to "无语",
        463 to "新年快乐",
        464 to "马上到",
        465 to "拆红包",
        466 to "羞羞哒",
        467 to "摇花手",
        468 to "失眠",
        469 to "坚毅",
        470 to "马到成功",
        471 to "深情",
        472 to "心动",
        473 to "爱意",
        474 to "给你一拳",
        475 to "干饭",
        476 to "不是吧",
        477 to "你懂的",
        478 to "对的对的",
        479 to "不对不对",
        480 to "散味儿",
        481 to "学习",
        482 to "热化了",
        483 to "略",
        484 to "比爱心",
        485 to "开学啦",
        486 to "开学啦2",
        487 to "开学啦3",
        488 to "开学大吉",
        489 to "知识增加",
        490 to "能送我吗",
        491 to "自信学霸",
        492 to "让我细品",
        493 to "又是早八",
        494 to "举杯邀月",
        495 to "兔来",
        496 to "阴晴圆缺",
        497 to "休假了",
        498 to "中!",
        499 to "观月C位",
        500 to "秋秋赏月",
        501 to "秋秋之约",
        502 to "秋秋泛舟",
        503 to "秋愿达成",
        504 to "同你玩",
        505 to "送花花",
        506 to "捡到宝了",
        507 to "被发现了",
        508 to "马可波罗",
        509 to "李白",
        510 to "妲己",
        511 to "朵莉亚",
        512 to "王者召唤",
        513 to "王者开大",
        514 to "王者连招",
        515 to "王者再战",
        524 to "朵莉亚",
    )

    val availableAssetIds: Set<Int> = setOf(
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
        16, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32,
        33, 34, 35, 36, 37, 38, 39, 41, 42, 43, 46, 49, 50, 53, 54, 55,
        56, 57, 59, 60, 61, 63, 64, 66, 67, 69, 74, 75, 76, 77, 78, 79,
        81, 85, 86, 89, 96, 97, 98, 99, 100, 101, 102, 103, 104, 105, 106, 107,
        108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 123,
        124, 125, 126, 127, 128, 129, 130, 131, 132, 133, 134, 135, 136, 137, 138, 139,
        140, 141, 142, 143, 144, 145, 146, 147, 148, 149, 150, 151, 152, 153, 154, 155,
        156, 157, 158, 159, 160, 161, 162, 163, 164, 165, 166, 167, 168, 169, 170, 171,
        172, 173, 174, 175, 176, 177, 178, 179, 180, 181, 182, 183, 184, 185, 186, 187,
        188, 189, 190, 191, 192, 193, 194, 195, 196, 197, 198, 199, 200, 201, 202, 203,
        204, 205, 206, 207, 208, 209, 210, 211, 212, 213, 214, 215, 216, 217, 218, 219,
        220, 221, 222, 223, 224, 225, 226, 227, 228, 229, 230, 231, 232, 233, 234, 235,
        236, 237, 238, 239, 240, 241, 242, 243, 244, 245, 246, 247, 260, 261, 262, 263,
        264, 265, 266, 267, 268, 269, 270, 271, 272, 273, 274, 276, 277, 278, 279, 280,
        281, 282, 283, 284, 285, 286, 287, 288, 289, 290, 291, 292, 293, 294, 295, 296,
        297, 298, 299, 300, 301, 302, 303, 304, 305, 306, 307, 308, 309, 310, 311, 312,
        313, 314, 315, 316, 317, 318, 319, 320, 321, 322, 323, 324, 325, 326, 327, 328,
        329, 330, 331, 332, 333, 334, 335, 336, 337, 338, 339, 340, 341, 342, 343, 344,
        345, 346, 347, 348, 349, 350, 351, 352, 353, 354, 355, 356, 357, 358, 359, 360,
        361, 362, 363, 364, 365, 366, 367, 368, 369, 370, 371, 372, 373, 374, 375, 376,
        377, 378, 379, 380, 381, 382, 383, 384, 385, 386, 387, 388, 389, 390, 391, 392,
        393, 394, 395, 396, 397, 398, 399, 400, 401, 402, 403, 404, 405, 406, 407, 408,
        409, 410, 411, 412, 413, 415, 416, 417, 418, 419, 420, 421, 422, 423, 424, 425,
        426, 427, 428, 429, 430, 431, 432, 433, 434, 435, 436, 437, 438, 439, 440, 441,
        442, 443, 444, 445, 446, 447, 448, 449, 450, 451, 452, 453, 454, 455, 456, 457,
        458, 459, 460, 461, 462, 463, 464, 465, 466, 467, 468, 469, 470, 471, 472, 473,
        474, 475, 476, 477, 478, 479, 480, 481, 482, 483, 484, 485, 486, 487, 488, 489,
        490, 491, 492, 493, 494, 495, 496, 497, 498, 499, 500, 501, 502, 503, 504, 505,
        506, 507, 508, 509, 510, 511, 512, 513, 514, 515, 524, 538, 539, 540,
    )

    val commonPickerIds: List<Int> = listOf(
        14, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 16,
        18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 32, 34, 36,
        37, 38, 39, 46, 49, 53, 63, 66, 67, 74, 75, 76, 77, 78, 79, 85,
        89, 96, 97, 98, 99, 100, 101, 102, 103, 104, 106, 109, 111, 173, 174, 175,
        176, 177, 178, 179, 180, 181, 182, 183, 212, 265, 277, 285, 293, 294, 305, 306,
        307, 311, 312, 314, 317, 318, 319, 320, 324, 326, 337, 338, 344, 352, 353, 355,
        356,
    )

    val superEmojiSpecs: List<QqSuperEmojiSpec> = listOf(
        QqSuperEmojiSpec(311, 1, 1),
        QqSuperEmojiSpec(312, 1, 2),
        QqSuperEmojiSpec(314, 1, 4),
        QqSuperEmojiSpec(317, 1, 7),
        QqSuperEmojiSpec(318, 1, 8),
        QqSuperEmojiSpec(319, 1, 9),
        QqSuperEmojiSpec(320, 1, 10),
        QqSuperEmojiSpec(324, 1, 12),
        QqSuperEmojiSpec(114, 1, 13, lottieType = 2, randomMax = 5),
        QqSuperEmojiSpec(325, 1, 14),
        QqSuperEmojiSpec(326, 1, 15),
        QqSuperEmojiSpec(5, 1, 16),
        QqSuperEmojiSpec(53, 1, 17),
        QqSuperEmojiSpec(137, 1, 18),
        QqSuperEmojiSpec(333, 1, 19),
        QqSuperEmojiSpec(338, 1, 20),
        QqSuperEmojiSpec(339, 1, 21),
        QqSuperEmojiSpec(337, 1, 22),
        QqSuperEmojiSpec(341, 1, 24),
        QqSuperEmojiSpec(346, 1, 25),
        QqSuperEmojiSpec(342, 1, 26),
        QqSuperEmojiSpec(343, 1, 27),
        QqSuperEmojiSpec(344, 1, 28),
        QqSuperEmojiSpec(345, 1, 29),
        QqSuperEmojiSpec(351, 1, 30),
        QqSuperEmojiSpec(350, 1, 31),
        QqSuperEmojiSpec(349, 1, 32),
        QqSuperEmojiSpec(358, 1, 33, lottieType = 2, randomMax = 6),
        QqSuperEmojiSpec(359, 1, 34, lottieType = 2, randomMax = 3),
        QqSuperEmojiSpec(74, 1, 35),
        QqSuperEmojiSpec(75, 1, 36),
        QqSuperEmojiSpec(181, 1, 37),
        QqSuperEmojiSpec(392, 1, 38, lottieType = 3),
        QqSuperEmojiSpec(393, 1, 39, lottieType = 3),
        QqSuperEmojiSpec(394, 1, 40, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(395, 1, 41),
        QqSuperEmojiSpec(415, 1, 43, lottieType = 3),
        QqSuperEmojiSpec(416, 1, 44, lottieType = 3),
        QqSuperEmojiSpec(417, 1, 45, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(418, 1, 46),
        QqSuperEmojiSpec(419, 1, 47, lottieType = 3),
        QqSuperEmojiSpec(420, 1, 48, lottieType = 3),
        QqSuperEmojiSpec(421, 1, 49, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(422, 1, 50),
        QqSuperEmojiSpec(423, 1, 51),
        QqSuperEmojiSpec(424, 1, 52),
        QqSuperEmojiSpec(425, 1, 53),
        QqSuperEmojiSpec(426, 1, 54),
        QqSuperEmojiSpec(427, 1, 55),
        QqSuperEmojiSpec(429, 1, 56, lottieType = 3),
        QqSuperEmojiSpec(430, 1, 57, lottieType = 3),
        QqSuperEmojiSpec(431, 1, 58, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(432, 1, 59),
        QqSuperEmojiSpec(452, 1, 60),
        QqSuperEmojiSpec(450, 1, 61),
        QqSuperEmojiSpec(451, 1, 62),
        QqSuperEmojiSpec(453, 1, 63),
        QqSuperEmojiSpec(454, 1, 64),
        QqSuperEmojiSpec(455, 1, 65),
        QqSuperEmojiSpec(456, 1, 66),
        QqSuperEmojiSpec(457, 1, 67),
        QqSuperEmojiSpec(458, 1, 68),
        QqSuperEmojiSpec(459, 1, 69),
        QqSuperEmojiSpec(460, 1, 70),
        QqSuperEmojiSpec(461, 1, 71),
        QqSuperEmojiSpec(462, 1, 72),
        QqSuperEmojiSpec(485, 1, 87, lottieType = 3),
        QqSuperEmojiSpec(486, 1, 88, lottieType = 3),
        QqSuperEmojiSpec(487, 1, 89, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(488, 1, 90),
        QqSuperEmojiSpec(500, 1, 102, lottieType = 3),
        QqSuperEmojiSpec(501, 1, 103, lottieType = 3),
        QqSuperEmojiSpec(502, 1, 104, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(503, 1, 105),
        QqSuperEmojiSpec(512, 1, 114, lottieType = 3),
        QqSuperEmojiSpec(513, 1, 115, lottieType = 3),
        QqSuperEmojiSpec(514, 1, 116, lottieType = 3, randomMax = 6),
        QqSuperEmojiSpec(515, 1, 117),
        QqSuperEmojiSpec(364, 2, 1),
        QqSuperEmojiSpec(366, 2, 2),
        QqSuperEmojiSpec(362, 2, 3),
        QqSuperEmojiSpec(397, 2, 4),
        QqSuperEmojiSpec(396, 2, 5),
        QqSuperEmojiSpec(360, 2, 6),
        QqSuperEmojiSpec(361, 2, 7),
        QqSuperEmojiSpec(363, 2, 8),
        QqSuperEmojiSpec(365, 2, 9),
        QqSuperEmojiSpec(367, 2, 10),
        QqSuperEmojiSpec(413, 3, 1),
        QqSuperEmojiSpec(405, 3, 2),
        QqSuperEmojiSpec(404, 3, 3),
        QqSuperEmojiSpec(406, 3, 4),
        QqSuperEmojiSpec(410, 3, 5),
        QqSuperEmojiSpec(411, 3, 6),
        QqSuperEmojiSpec(407, 3, 7),
        QqSuperEmojiSpec(408, 3, 8),
        QqSuperEmojiSpec(412, 3, 9),
        QqSuperEmojiSpec(409, 3, 10),
        QqSuperEmojiSpec(403, 4, 1),
        QqSuperEmojiSpec(402, 4, 2),
        QqSuperEmojiSpec(390, 4, 3),
        QqSuperEmojiSpec(391, 4, 4),
        QqSuperEmojiSpec(388, 4, 5),
        QqSuperEmojiSpec(389, 4, 6),
        QqSuperEmojiSpec(386, 4, 7),
        QqSuperEmojiSpec(385, 4, 8),
        QqSuperEmojiSpec(384, 4, 9),
        QqSuperEmojiSpec(387, 4, 10),
        QqSuperEmojiSpec(463, 4, 11),
        QqSuperEmojiSpec(464, 4, 12),
        QqSuperEmojiSpec(465, 4, 13),
        QqSuperEmojiSpec(466, 4, 14),
        QqSuperEmojiSpec(467, 4, 15),
        QqSuperEmojiSpec(468, 4, 16),
        QqSuperEmojiSpec(469, 4, 17),
        QqSuperEmojiSpec(471, 4, 73),
        QqSuperEmojiSpec(472, 4, 74),
        QqSuperEmojiSpec(473, 4, 75),
        QqSuperEmojiSpec(474, 4, 76),
        QqSuperEmojiSpec(475, 4, 77),
        QqSuperEmojiSpec(476, 4, 78),
        QqSuperEmojiSpec(477, 4, 79),
        QqSuperEmojiSpec(478, 4, 80),
        QqSuperEmojiSpec(479, 4, 81),
        QqSuperEmojiSpec(480, 4, 82),
        QqSuperEmojiSpec(481, 4, 83),
        QqSuperEmojiSpec(482, 4, 84),
        QqSuperEmojiSpec(483, 4, 85),
        QqSuperEmojiSpec(484, 4, 86),
        QqSuperEmojiSpec(489, 4, 91),
        QqSuperEmojiSpec(490, 4, 92),
        QqSuperEmojiSpec(491, 4, 93),
        QqSuperEmojiSpec(492, 4, 94),
        QqSuperEmojiSpec(493, 4, 95),
        QqSuperEmojiSpec(494, 4, 96),
        QqSuperEmojiSpec(495, 4, 97),
        QqSuperEmojiSpec(496, 4, 98),
        QqSuperEmojiSpec(497, 4, 99),
        QqSuperEmojiSpec(498, 4, 100),
        QqSuperEmojiSpec(499, 4, 101),
        QqSuperEmojiSpec(504, 4, 106),
        QqSuperEmojiSpec(505, 4, 107),
        QqSuperEmojiSpec(506, 4, 108),
        QqSuperEmojiSpec(507, 4, 109),
        QqSuperEmojiSpec(508, 4, 110),
        QqSuperEmojiSpec(509, 4, 111),
        QqSuperEmojiSpec(510, 4, 112),
        QqSuperEmojiSpec(511, 4, 113),
        QqSuperEmojiSpec(524, 4, 126),
        QqSuperEmojiSpec(382, 5, 1),
        QqSuperEmojiSpec(383, 5, 2),
        QqSuperEmojiSpec(401, 5, 3),
        QqSuperEmojiSpec(400, 5, 4),
        QqSuperEmojiSpec(380, 5, 5),
        QqSuperEmojiSpec(381, 5, 6),
        QqSuperEmojiSpec(379, 5, 7),
        QqSuperEmojiSpec(376, 5, 8),
        QqSuperEmojiSpec(378, 5, 9),
        QqSuperEmojiSpec(377, 5, 10),
        QqSuperEmojiSpec(399, 6, 1),
        QqSuperEmojiSpec(398, 6, 2),
        QqSuperEmojiSpec(373, 6, 3),
        QqSuperEmojiSpec(370, 6, 4),
        QqSuperEmojiSpec(375, 6, 5),
        QqSuperEmojiSpec(368, 6, 6),
        QqSuperEmojiSpec(369, 6, 7),
        QqSuperEmojiSpec(371, 6, 8),
        QqSuperEmojiSpec(372, 6, 9),
        QqSuperEmojiSpec(374, 6, 10),
        QqSuperEmojiSpec(433, 7, 1),
        QqSuperEmojiSpec(442, 7, 2),
        QqSuperEmojiSpec(439, 7, 3),
        QqSuperEmojiSpec(434, 7, 4),
        QqSuperEmojiSpec(440, 7, 5),
        QqSuperEmojiSpec(437, 7, 6),
        QqSuperEmojiSpec(436, 7, 7),
        QqSuperEmojiSpec(438, 7, 8),
        QqSuperEmojiSpec(435, 7, 9),
        QqSuperEmojiSpec(441, 7, 10),
    )

    val superEmojiByFaceId: Map<Int, QqSuperEmojiSpec> by lazy { superEmojiSpecs.associateBy { it.faceId } }

    val superEmojiIds: List<Int> by lazy { superEmojiSpecs.map { it.faceId }.filter { it in availableAssetIds } }

    val sortedAvailableAssetIds: List<Int> by lazy { availableAssetIds.sorted() }

    val remainingPickerIds: List<Int> by lazy {
        val excluded = commonPickerIds.toSet() + superEmojiIds.toSet()
        sortedAvailableAssetIds.filterNot { it in excluded }
    }

    // Flat O(1) dense lookup tables eliminating Int boxing and per-call asset URI String allocations.
    private const val DENSE_TABLE_SIZE = 1024

    // 128-byte bitset for O(1) hasAsset(0..1023) without forcing denseAssetUris String allocation.
    private val denseAvailableBits: LongArray = LongArray(DENSE_TABLE_SIZE / 64).apply {
        for (id in availableAssetIds) {
            if (id in 0 until DENSE_TABLE_SIZE) {
                this[id ushr 6] = this[id ushr 6] or (1L shl (id and 63))
            }
        }
    }

    private val denseAssetUris: Array<String?> by lazy {
        Array<String?>(DENSE_TABLE_SIZE) { null }.apply {
            for (id in availableAssetIds) {
                if (id in 0 until DENSE_TABLE_SIZE) {
                    this[id] = "file:///android_asset/faces/${id.toString().padStart(3, '0')}.webp"
                }
            }
        }
    }

    private val denseNames: Array<String?> by lazy {
        Array<String?>(DENSE_TABLE_SIZE) { null }.apply {
            for ((id, name) in nameById) {
                if (id in 0 until DENSE_TABLE_SIZE) {
                    this[id] = name
                }
            }
        }
    }

    private val denseBracketNames: Array<String?> by lazy {
        Array<String?>(DENSE_TABLE_SIZE) { null }.apply {
            for ((id, name) in nameById) {
                if (id in 0 until DENSE_TABLE_SIZE) {
                    this[id] = "[$name]"
                }
            }
        }
    }

    private val denseSuperSpecs: Array<QqSuperEmojiSpec?> by lazy {
        Array<QqSuperEmojiSpec?>(DENSE_TABLE_SIZE) { null }.apply {
            for (spec in superEmojiSpecs) {
                if (spec.faceId in 0 until DENSE_TABLE_SIZE) {
                    this[spec.faceId] = spec
                }
            }
        }
    }

    internal fun formatBracketName(id: Int): String {
        if (id in 0 until DENSE_TABLE_SIZE) {
            denseBracketNames[id]?.let { return it }
        }
        return "[${displayName(id)}]"
    }

    fun prewarmPickerFaceIds(
        recentFaceIds: List<Int> = emptyList(),
        limit: Int = 56,
    ): List<Int> {
        val maxCount = limit.coerceAtLeast(0)
        if (maxCount == 0) return emptyList()
        val seen = HashSet<Int>(maxCount)
        val result = ArrayList<Int>(maxCount)
        fun addSequence(ids: Iterable<Int>) {
            for (id in ids) {
                if (result.size >= maxCount) break
                if (hasAsset(id) && seen.add(id)) {
                    result.add(id)
                }
            }
        }
        addSequence(recentFaceIds)
        addSequence(superEmojiIds)
        addSequence(commonPickerIds)
        return result
    }

    internal fun hasAsset(id: Int): Boolean =
        if (id in 0 until DENSE_TABLE_SIZE) {
            (denseAvailableBits[id ushr 6] and (1L shl (id and 63))) != 0L
        } else {
            id in availableAssetIds
        }

    fun isSuperEmoji(faceId: Int): Boolean =
        if (faceId in 0 until DENSE_TABLE_SIZE) denseSuperSpecs[faceId] != null else faceId in superEmojiByFaceId

    // Single-stage super emojis whose start and end frames fade out / clear the canvas.
    private val superEmojiRestingProgressByPath: Map<String, Float> = mapOf(
        "qlottie/1/26/26.json.gz" to 0.50f, // 酸Q (faceId 342)
    )

    fun superEmojiRestingProgress(assetPath: String): Float? =
        superEmojiRestingProgressByPath[assetPath]

    fun resolveSuperEmojiLottiePaths(faceId: Int, resultId: Int?): QqSuperEmojiLottiePaths? {
        val spec = (if (faceId in 0 until DENSE_TABLE_SIZE) denseSuperSpecs[faceId] else superEmojiByFaceId[faceId])
            ?: return null
        val baseDir = "qlottie/${spec.packId}/${spec.lottieId}"
        val basePath = "$baseDir/${spec.lottieId}.json.gz"
        val variantPath = resultId?.let { "$baseDir/${spec.lottieId}_$it.json.gz" }
        return if (spec.lottieType == 3 && variantPath != null) {
            QqSuperEmojiLottiePaths(primaryAssetPath = variantPath, resultAssetPath = null)
        } else {
            QqSuperEmojiLottiePaths(primaryAssetPath = basePath, resultAssetPath = variantPath)
        }
    }

    fun buildSuperEmojiMessage(faceId: Int, randomResult: Int? = null): String? {
        val spec = (if (faceId in 0 until DENSE_TABLE_SIZE) denseSuperSpecs[faceId] else superEmojiByFaceId[faceId])
            ?: return null
        val max = spec.randomMax
        return if (max != null) {
            val result = (randomResult ?: (1..max).random()).coerceIn(1, max)
            "[QLottie: ${spec.lottieId},${spec.faceId},$result]"
        } else {
            "[QLottie: ${spec.lottieId},${spec.faceId}]"
        }
    }

    fun formatSuperEmojiResultLabel(faceId: Int, resultId: Int?): String? {
        if (resultId == null) return null
        return when (faceId) {
            358 -> "${resultId}点"
            359 -> when (resultId) {
                1 -> "布"
                2 -> "剪刀"
                3 -> "石头"
                else -> "#$resultId"
            }
            else -> "#$resultId"
        }
    }

    fun assetUri(id: Int): String? {
        if (id in 0 until DENSE_TABLE_SIZE) {
            return denseAssetUris[id]
        }
        return if (id in availableAssetIds) "file:///android_asset/faces/${id.toString().padStart(3, '0')}.webp" else null
    }

    fun displayName(id: Int): String {
        if (id in 0 until DENSE_TABLE_SIZE) {
            denseNames[id]?.let { return it }
            return "表情#$id"
        }
        return nameById[id] ?: "表情#$id"
    }

    fun reactionAssetUri(id: String, type: Int): String? {
        if (type != 1) return null
        val faceId = id.trim().toIntOrNull() ?: return null
        return assetUri(faceId)
    }

    fun reactionContentDescription(id: String, type: Int, fallback: String): String {
        if (type == 1) {
            val faceId = id.trim().toIntOrNull()
            if (faceId != null) return displayName(faceId)
        }
        return fallback
    }
}
