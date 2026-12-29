package com.github.iscle.gladendsp.di

import com.github.iscle.gladendsp.data.repository.AdapterRepositoryImpl
import com.github.iscle.gladendsp.data.transport.BluetoothSppTransport
import com.github.iscle.gladendsp.data.transport.SerialTransport
import com.github.iscle.gladendsp.data.transport.UsbSerialTransport
import com.github.iscle.gladendsp.domain.repository.AdapterRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Bluetooth

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Usb

/** Everything that reaches out of the phone. */
@Module
@InstallIn(SingletonComponent::class)
abstract class HardwareModule {

    @Binds
    @Bluetooth
    abstract fun bluetoothTransport(impl: BluetoothSppTransport): SerialTransport

    @Binds
    @Usb
    abstract fun usbTransport(impl: UsbSerialTransport): SerialTransport

    @Binds
    abstract fun adapterRepository(impl: AdapterRepositoryImpl): AdapterRepository
}
