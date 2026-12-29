import { useState } from 'react'
import { ScrollView, Text, useColorScheme } from 'react-native'
import { SafeAreaView } from 'react-native-safe-area-context'
import { BottomNav, type BottomNavItem } from '@/components/ui/bottom-nav'
import { SegmentedControl } from '@/components/ui/segmented-control'
import { Calendar } from '@/components/ui/calendar'
import { toast } from '@/components/ui/toast'
import { StatefulButton } from '@/components/ui/stateful-button'
import { ActionSheet } from '@/components/ui/action-sheet'

const tabs: BottomNavItem[] = [
  {key: 'day', label: 'Today', icon: 'home'},
  {key: 'roll', label: 'Register', icon: 'activity'},
  {key: 'plan', label: 'Plan', icon: 'projects'},
  {key: 'board', label: 'Notices', icon: 'inbox'},
  {key: 'more', label: 'More', icon: 'browse'},
]

/** Interaction samples only. No account, storage, network or publish API. */
export default function Preview() {
  const [tab, changeTab] = useState('day')
  const [role, changeRole] = useState('Student')
  const [mark, setMark] = useState('')
  const [date, setDate] = useState(new Date())
  const [open, setOpen] = useState(false)
  const night = useColorScheme() === 'dark'
  const color = night ? '#ecf5f2' : '#17231f'
  const title = {color, fontSize: 20, fontWeight: '600' as const}
  return <SafeAreaView style={{flex: 1, backgroundColor: night ? '#10141b' : '#f6f7f2'}}>
    <ScrollView contentContainerStyle={{gap: 20, padding: 20}}>
      <Text style={title}>CampusOne · Control preview</Text>
      <SegmentedControl options={['Student', 'Moderator']} value={role}
        onValueChange={v => { changeRole(v); setOpen(false) }} variant="underline" />
      {(tab === 'plan' || tab === 'day') && <Calendar value={date} onChange={setDate} />}
      {(tab === 'roll' || tab === 'day') && <>
        <Text style={title}>Attendance · {date.toLocaleDateString()}</Text>
        <SegmentedControl size="lg" options={['Present', 'Absent', 'Cancelled']}
          value={mark} onValueChange={v => { setMark(v); toast(v) }} />
      </>}
      {tab === 'board' && <>
        <Text style={title}>Notice board</Text>
        {role === 'Moderator' && <StatefulButton onPress={() => setOpen(true)}>New notice</StatefulButton>}
        <ActionSheet open={open} onOpenChange={setOpen} title="Preview audience"
          actions={['Section', 'Semester', 'Campus'].map(label => ({
            label, onPress: () => { toast(label); setOpen(false) }
          }))} />
      </>}
      {tab === 'more' && <Text style={title}>{role}</Text>}
    </ScrollView>
    <BottomNav variant="indicator" showLabels items={tabs} value={tab} onValueChange={changeTab} />
  </SafeAreaView>
}
