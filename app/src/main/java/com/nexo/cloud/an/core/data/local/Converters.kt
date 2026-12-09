package com.nexo.cloud.an.core.data.local

import androidx.room.TypeConverter
import com.nexo.cloud.an.core.model.LinkStatus
import com.nexo.cloud.an.core.model.MediaCategory
import com.nexo.cloud.an.core.model.TransferStatus
import com.nexo.cloud.an.core.model.TransferType

class Converters {
    @TypeConverter
    fun fromMediaCategory(value: MediaCategory): String = value.name

    @TypeConverter
    fun toMediaCategory(value: String): MediaCategory =
        runCatching { MediaCategory.valueOf(value) }.getOrDefault(MediaCategory.OTHER)

    @TypeConverter
    fun fromLinkStatus(value: LinkStatus): String = value.name

    @TypeConverter
    fun toLinkStatus(value: String): LinkStatus =
        runCatching { LinkStatus.valueOf(value) }.getOrDefault(LinkStatus.LINKED)

    @TypeConverter
    fun fromTransferType(value: TransferType): String = value.name

    @TypeConverter
    fun toTransferType(value: String): TransferType =
        runCatching { TransferType.valueOf(value) }.getOrDefault(TransferType.DOWNLOAD)

    @TypeConverter
    fun fromTransferStatus(value: TransferStatus): String = value.name

    @TypeConverter
    fun toTransferStatus(value: String): TransferStatus =
        runCatching { TransferStatus.valueOf(value) }.getOrDefault(TransferStatus.QUEUED)
}
