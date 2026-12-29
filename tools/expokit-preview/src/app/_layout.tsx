import { Stack } from 'expo-router'
import { GestureHandlerRootView } from 'react-native-gesture-handler'
import { AppTheme } from '@/lib/kit-theme'
import { Toaster } from '@/components/ui/toast'

export default function Root() {
  return <GestureHandlerRootView style={{ flex: 1 }}>
    <AppTheme>
      <Stack screenOptions={{headerShown: false}} />
      <Toaster position="top" />
    </AppTheme>
  </GestureHandlerRootView>
}
