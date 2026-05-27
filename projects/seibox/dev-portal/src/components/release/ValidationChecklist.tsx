import { List, Tag } from 'antd';
import { CheckCircleFilled, CloseCircleFilled } from '@ant-design/icons';
import type { ValidationDetails } from '../../services/api';

interface ValidationChecklistProps {
  validation: ValidationDetails;
}

interface CheckItem {
  label: string;
  passed: boolean;
}

/**
 * 校验清单组件。
 * 展示每项检查的通过/失败状态。
 */
export default function ValidationChecklist({
  validation,
}: ValidationChecklistProps) {
  const items: CheckItem[] = [
    { label: 'manifest.json 已发现', passed: validation.manifestFound },
    { label: '入口文件存在', passed: validation.entryFound },
    { label: 'shell.html 存在', passed: validation.shellFound },
    {
      label: '资源引用完整性',
      passed: validation.assetsResolved,
    },
  ];

  return (
    <div style={{ marginTop: 16 }}>
      <List
        size="small"
        header={
          <div>
            校验结果
            <Tag
              color={validation.checksPassed === validation.checksTotal ? 'success' : 'error'}
              style={{ marginLeft: 8 }}
            >
              {validation.checksPassed} / {validation.checksTotal}
            </Tag>
          </div>
        }
        dataSource={items}
        renderItem={(item) => (
          <List.Item>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
              {item.passed ? (
                <CheckCircleFilled className="validation-item-pass" />
              ) : (
                <CloseCircleFilled className="validation-item-fail" />
              )}
              <span>{item.label}</span>
            </div>
          </List.Item>
        )}
      />
    </div>
  );
}
