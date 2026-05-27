import { Steps } from 'antd';
import {
  CloudUploadOutlined,
  FileSearchOutlined,
  CheckCircleOutlined,
} from '@ant-design/icons';

export type StudioStep = 'upload' | 'inspect' | 'publish';

interface StepNavigatorProps {
  current: StudioStep;
}

const stepMap: Record<StudioStep, number> = {
  upload: 0,
  inspect: 1,
  publish: 2,
};

const items = [
  {
    title: '上传游戏包',
    description: '拖拽或选择 zip 文件',
    icon: <CloudUploadOutlined />,
  },
  {
    title: '确认识别信息',
    description: '校验 manifest 与资源',
    icon: <FileSearchOutlined />,
  },
  {
    title: '发布完成',
    description: '版本已入库',
    icon: <CheckCircleOutlined />,
  },
];

export default function StepNavigator({ current }: StepNavigatorProps) {
  return (
    <div className="step-navigator">
      <Steps
        direction="vertical"
        current={stepMap[current]}
        items={items}
      />
    </div>
  );
}
